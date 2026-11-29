package app.olauncher.helper

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ContextThemeWrapper
import app.olauncher.R
import app.olauncher.data.Prefs

/**
 * Applies a user-selected font across the whole UI.
 *
 * Predefined options are built-in Android font families ("serif", "monospace", …) so
 * nothing has to be bundled and there are no licensing concerns. The user can also
 * import a custom .ttf/.otf file, which is copied into the app's private storage and
 * loaded with [Typeface.createFromFile].
 *
 * The font is applied with a [LayoutInflater.Factory2] that rewrites the typeface of
 * every inflated TextView (and its subclasses: EditText, Button, SearchView's text…)
 * while preserving each view's original style (normal / bold / italic). Because the
 * factory delegates view creation to AppCompat's own delegate, AppCompat widget
 * substitution keeps working — it must therefore be installed *before*
 * `super.onCreate()`, otherwise AppCompat installs its factory first.
 */
object FontHelper {

    // The "custom:" prefix in Prefs.fontFamily marks a user-imported font.
    const val CUSTOM_PREFIX = "custom:"

    @Volatile
    private var typeface: Typeface? = null

    /** (Re)reads the selected font from prefs and caches the resolved typeface. */
    fun reload(context: Context): Typeface? {
        val prefs = Prefs(context)
        val family = prefs.fontFamily
        typeface = when {
            family.isBlank() -> null
            family.startsWith(CUSTOM_PREFIX) -> runCatching {
                prefs.customFontPath.takeIf { it.isNotBlank() }?.let { Typeface.createFromFile(it) }
            }.getOrNull()

            else -> runCatching { Typeface.create(family, Typeface.NORMAL) }.getOrNull()
        }
        return typeface
    }

    /** Applies the selected font to a TextView created in code, preserving its style. */
    fun applyTo(view: TextView) {
        val base = typeface ?: return
        view.typeface = Typeface.create(base, view.typeface?.style ?: Typeface.NORMAL)
    }

    private class SurfaceContext(base: Context, val family: String, private val source: LayoutInflater) : ContextWrapper(base) {
        private val inflater by lazy { source.cloneInContext(this) }
        override fun getSystemService(name: String): Any? =
            if (name == Context.LAYOUT_INFLATER_SERVICE) inflater else super.getSystemService(name)
    }

    /** Each launcher surface gets its own scaled resources, including recycled rows. */
    fun surfaceInflater(inflater: LayoutInflater, home: Boolean): LayoutInflater {
        val prefs = Prefs(inflater.context)
        val config = Configuration(inflater.context.resources.configuration).apply {
            fontScale = prefs.surfaceTextSizeScale(home)
        }
        // Keep AppCompat's theme attached to the scaled resources. Copying a theme
        // onto a framework wrapper with theme ID 0 loses AppCompat attributes on API 29.
        val configured = ContextThemeWrapper(inflater.context, R.style.AppTheme).apply {
            applyOverrideConfiguration(config)
        }
        val context = SurfaceContext(configured, prefs.surfaceFontFamily(home), inflater)
        return LayoutInflater.from(context)
    }

    private fun surfaceFamily(context: Context): String? {
        var current = context
        while (current is ContextWrapper) {
            if (current is SurfaceContext) return current.family
            val next = current.baseContext
            if (next === current) break
            current = next
        }
        return null
    }

    private fun applySurface(view: TextView, context: Context) {
        val family = surfaceFamily(context)
        if (family == null) { applyTo(view); return }
        val base = when {
            family.isBlank() -> return // Preserve the XML default family and weight.
            family.startsWith(CUSTOM_PREFIX) -> runCatching {
                Typeface.createFromFile(Prefs(context).customFontPath)
            }.getOrNull() ?: return
            else -> Typeface.create(family, Typeface.NORMAL)
        }
        view.typeface = Typeface.create(base, view.typeface?.style ?: Typeface.NORMAL)
    }

    /** Installs the typeface-rewriting factory on the activity's LayoutInflater. */
    fun install(activity: AppCompatActivity) {
        val inflater = activity.layoutInflater
        // Setting factory2 twice throws; only install when nothing else has claimed it.
        if (inflater.factory2 != null) return
        val delegate = activity.delegate
        inflater.factory2 = object : LayoutInflater.Factory2 {
            override fun onCreateView(
                parent: View?,
                name: String,
                context: Context,
                attrs: AttributeSet,
            ): View? {
                val view = delegate.createView(parent, name, context, attrs)
                    ?: if ((typeface != null || surfaceFamily(context) != null) && name != "view") {
                        // AppCompat leaves some widgets to the platform inflater when it returns null.
                        // Create them here so explicit AppCompat tags and native TextClocks are styled too.
                        val prefix = if ('.' in name) null else "android.widget."
                        try {
                            inflater.cloneInContext(context).createView(name, prefix, attrs)
                        } catch (_: ClassNotFoundException) {
                            null
                        }
                    } else {
                        null
                    }
                if (view is TextView) applySurface(view, context)
                return view
            }

            override fun onCreateView(name: String, context: Context, attrs: AttributeSet): View? =
                onCreateView(null, name, context, attrs)
        }
    }

}
