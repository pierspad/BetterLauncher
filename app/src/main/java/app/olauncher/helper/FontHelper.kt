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
import java.io.File
import java.util.concurrent.ConcurrentHashMap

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
    private val familyCache = ConcurrentHashMap<String, Typeface>()
    private val customLock = Any()
    private var customCacheKey: Triple<String, Long, Long>? = null
    private var customCacheTypeface: Typeface? = null

    private fun resolveCustomTypeface(path: String): Typeface? {
        if (path.isBlank()) return null
        val file = File(path)
        val key = Triple(path, file.lastModified(), file.length())
        synchronized(customLock) {
            if (key == customCacheKey) return customCacheTypeface
        }
        val loaded = runCatching { Typeface.createFromFile(file) }.getOrNull()
        synchronized(customLock) {
            customCacheKey = key
            customCacheTypeface = loaded
        }
        return loaded
    }

    private fun resolveFamilyTypeface(family: String, customPath: String): Typeface? = when {
        family.isBlank() -> null
        family.startsWith(CUSTOM_PREFIX) -> resolveCustomTypeface(customPath)
        else -> familyCache.getOrPut(family) {
            runCatching { Typeface.create(family, Typeface.NORMAL) }.getOrNull() ?: return null
        }
    }

    /** (Re)reads the selected font from prefs and caches the resolved typeface. */
    fun reload(context: Context): Typeface? {
        synchronized(customLock) {
            customCacheKey = null
            customCacheTypeface = null
        }
        val prefs = Prefs(context)
        typeface = resolveFamilyTypeface(prefs.fontFamily, prefs.customFontPath)
        return typeface
    }

    /** Applies the selected font to a TextView created in code, preserving its style. */
    fun applyTo(view: TextView) {
        val base = typeface ?: return
        view.typeface = Typeface.create(base, view.typeface?.style ?: Typeface.NORMAL)
    }

    private class SurfaceContext(
        base: Context,
        val family: String,
        val baseTypeface: Typeface?,
        private val source: LayoutInflater,
    ) : ContextWrapper(base) {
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
        val family = prefs.surfaceFontFamily(home)
        val resolvedBase = resolveFamilyTypeface(family, prefs.customFontPath)
        val context = SurfaceContext(configured, family, resolvedBase, inflater)
        return LayoutInflater.from(context)
    }

    private fun surfaceContext(context: Context): SurfaceContext? {
        var current = context
        while (current is ContextWrapper) {
            if (current is SurfaceContext) return current
            val next = current.baseContext
            if (next === current) break
            current = next
        }
        return null
    }

    private fun applySurface(view: TextView, context: Context) {
        val surface = surfaceContext(context)
        if (surface == null) { applyTo(view); return }
        if (surface.family.isBlank()) return // Preserve the XML default family and weight.
        val base = surface.baseTypeface ?: return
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
                    ?: if ((typeface != null || surfaceContext(context) != null) && name != "view") {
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
