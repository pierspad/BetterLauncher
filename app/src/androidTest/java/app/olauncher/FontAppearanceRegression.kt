package app.olauncher

import android.content.Intent
import android.content.Context
import android.content.ContextWrapper
import androidx.core.content.edit
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.TextClock
import android.widget.LinearLayout
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.Color
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.olauncher.data.Prefs
import app.olauncher.helper.FontHelper
import app.olauncher.ui.FontAppearance
import app.olauncher.ui.showFontAppearanceEditor

/** Apply/cancel and linked-surface behavior for the staged font editor. */
fun runFontAppearanceRegression(instrumentation: android.app.Instrumentation) {
    val activity = instrumentation.startActivitySync(Intent(
        instrumentation.targetContext, SettingsLifecycleHostActivity::class.java
    ).putExtra(SettingsLifecycleHostActivity.REGRESSION_EXTRA, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    fun main(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { try { block() } catch (error: Throwable) { failure = error } }
        failure?.let { throw it }
    }
    fun findText(root: View, text: String): TextView? {
        if (root is TextView && root.text.toString() == text) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) {
            findText(root.getChildAt(i), text)?.let { return it }
        }
        return null
    }
    fun findDescription(root: View, description: String): View? {
        if (root.contentDescription?.toString() == description) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) {
            findDescription(root.getChildAt(i), description)?.let { return it }
        }
        return null
    }
    fun findTag(root: View, tag: String): View? {
        if (root.tag == tag) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) {
            findTag(root.getChildAt(i), tag)?.let { return it }
        }
        return null
    }
    fun positionIn(root: ViewGroup, view: View): IntArray {
        val rect = android.graphics.Rect()
        view.getDrawingRect(rect)
        root.offsetDescendantRectToMyCoords(view, rect)
        return intArrayOf(rect.left, rect.top)
    }
    val initial = FontAppearance(
        settingsFamily = "",
        homeFamily = "serif",
        drawerFamily = "monospace",
        linked = false,
        settingsScale = 1f,
        homeScale = 0.8f,
        drawerScale = 1.2f,
    )
    val prefs = Prefs(activity)
    val isolatedContext = object : ContextWrapper(activity) {
        override fun getSharedPreferences(name: String, mode: Int) =
            if (name == "com.pierspad.betterlauncher") baseContext.getSharedPreferences("font-editor-regression", mode)
            else baseContext.getSharedPreferences(name, mode)
    }
    val isolatedPrefs = Prefs(isolatedContext)
    try {
        var applied: FontAppearance? = null
        lateinit var fontGrid: RecyclerView
        lateinit var linkedRoot: View
        main {
            activity.setTheme(R.style.AppTheme)
            val dialog = showFontAppearanceEditor(activity.layoutInflater, prefs, initial) { applied = it }
            val root = dialog.window!!.decorView
            check(findTag(root, "font-surface-tab-2") == null) { "Home and drawer must share one target" }
            findText(root, activity.getString(android.R.string.cancel))!!.performClick()
            check(applied == null) { "Cancel must discard the draft" }
            val editor = showFontAppearanceEditor(activity.layoutInflater, prefs, initial) { applied = it }
            linkedRoot = editor.window!!.decorView
            findTag(linkedRoot, "font-surface-tab-1")!!.performClick()
            fontGrid = findTag(linkedRoot, "font-family-grid") as RecyclerView
            check((fontGrid.layoutManager as GridLayoutManager).spanCount == 2)
            val pitch = if (activity.resources.configuration.fontScale > 1.25f) 72 else 54
            check(fontGrid.layoutParams.height == 3 * (pitch * activity.resources.displayMetrics.density).toInt()) {
                "Font picker should show six choices in three rows"
            }
            fontGrid.scrollToPosition(11)
        }
        instrumentation.waitForIdleSync()
        main {
            fontGrid.findViewHolderForAdapterPosition(11)!!.itemView.performClick()
            findText(linkedRoot, activity.getString(R.string.save))!!.performClick()
            val customized = checkNotNull(applied)
            check(customized.homeFamily == "cursive" && customized.drawerFamily == "cursive" && customized.linked) {
                "Launcher font changes must apply to both Home and drawer"
            }
            check(customized.homeScale == customized.drawerScale)
            check(customized.settingsFamily == initial.settingsFamily && customized.settingsScale == initial.settingsScale)
            val linkedDialog = showFontAppearanceEditor(activity.layoutInflater, prefs, customized) { applied = it }
            val root = linkedDialog.window!!.decorView
            findTag(root, "font-surface-tab-1")!!.performClick()
            findTag(root, "font-link-lock")!!.performClick()
            check(!findTag(root, "font-surface-tab-1")!!.isEnabled && findTag(root, "font-surface-tab-0")!!.isSelected) {
                "Locking must select Settings and disable the whole launcher target"
            }
            findTag(root, "font-surface-tab-1")!!.performClick()
            check(findTag(root, "font-surface-tab-0")!!.isSelected) { "A disabled launcher target must not become active" }
            check((findTag(root, "font-family-grid") as RecyclerView).isEnabled) { "Shared Settings controls remain editable" }
            findText(root, activity.getString(R.string.save))!!.performClick()
            val shared = checkNotNull(applied)
            check(shared.homeFamily == "__inherit__" && shared.drawerFamily == "__inherit__")
            check(shared.homeScale == 0f && shared.drawerScale == 0f) {
                "Linking must follow both the Settings typeface and scale"
            }
            val resetDialog = showFontAppearanceEditor(activity.layoutInflater, prefs,
                shared.copy(settingsFamily = "monospace", settingsScale = 1.3f)) { applied = it }
            val resetRoot = resetDialog.window!!.decorView
            check(!findTag(resetRoot, "font-surface-tab-1")!!.isEnabled)
            findTag(resetRoot, "font-link-lock")!!.performClick()
            check(findTag(resetRoot, "font-surface-tab-1")!!.isEnabled) { "Unlocking must re-enable the launcher target" }
            findTag(resetRoot, "font-surface-tab-1")!!.performClick()
            findText(resetRoot, activity.getString(R.string.save))!!.performClick()
            val separate = checkNotNull(applied)
            check(separate.homeFamily == "monospace" && separate.homeScale == 1.3f) {
                "Unlinking should start from the current shared style"
            }
            val defaultDialog = showFontAppearanceEditor(activity.layoutInflater, prefs, separate) { applied = it }
            val defaultRoot = defaultDialog.window!!.decorView
            findTag(defaultRoot, "font-surface-tab-1")!!.performClick()
            findTag(defaultRoot, "font-reset")!!.performClick()
            findText(defaultRoot, activity.getString(R.string.save))!!.performClick()
            val defaults = checkNotNull(applied)
            check(defaults.homeFamily == "" && defaults.drawerFamily == "" && defaults.homeScale == 0.8f && defaults.drawerScale == 0.8f)
            check(defaults.settingsFamily == "monospace" && defaults.settingsScale == 1.3f) {
                "Launcher reset must preserve the separate Settings style"
            }

            for (scale in listOf(0.8f, 1.5f)) for (landscape in listOf(false, true)) {
                val widthDp = if (landscape) 800 else 400
                val heightDp = if (landscape) 400 else 800
                val config = android.content.res.Configuration(activity.resources.configuration).apply {
                    orientation = if (landscape) 2 else 1
                    fontScale = scale
                    screenWidthDp = widthDp
                    screenHeightDp = heightDp
                }
                val themed = android.view.ContextThemeWrapper(activity, R.style.AppTheme).apply {
                    applyOverrideConfiguration(config)
                }
                val previewDialog = showFontAppearanceEditor(activity.layoutInflater.cloneInContext(themed), prefs,
                    initial.copy(settingsScale = scale, homeFamily = "serif", drawerFamily = "serif",
                        homeScale = 0.8f, drawerScale = 0.8f, linked = true)) { }
                val decor = previewDialog.window!!.decorView
                val density = activity.resources.displayMetrics.density
                val width = (widthDp * density).toInt()
                val height = (heightDp * density).toInt()
                decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                decor.layout(0, 0, width, height)
                val stacked = scale > 1.3f && widthDp < 480
                val surfaceRow = checkNotNull(findTag(decor, "font-surface-tabs")) as LinearLayout
                val homeTabGroup = checkNotNull(findTag(decor, "font-surface-tab-1")) as LinearLayout
                val expectedOrientation = if (landscape || stacked) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                check(homeTabGroup.orientation == expectedOrientation && homeTabGroup.gravity == android.view.Gravity.CENTER) {
                    "Tab icon and label should be centered together for the current profile"
                }
                val settingsTabGroup = checkNotNull(findTag(decor, "font-surface-tab-0"))
                val homeTabContainer = checkNotNull(findTag(decor, "font-surface-tab-1"))
                val settingsPosition = positionIn(decor as ViewGroup, settingsTabGroup)
                val homePosition = positionIn(decor, homeTabContainer)
                val lockPosition = positionIn(decor, findTag(decor, "font-link-lock")!!)
                if (stacked) {
                    check(settingsPosition[1] < lockPosition[1] && lockPosition[1] < homePosition[1])
                    check(surfaceRow.orientation == LinearLayout.VERTICAL && settingsPosition[1] < homePosition[1])
                } else {
                    check(settingsPosition[0] < lockPosition[0] && lockPosition[0] < homePosition[0])
                    check(surfaceRow.orientation == LinearLayout.HORIZONTAL && settingsPosition[0] < homePosition[0])
                }
                val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
                decor.draw(android.graphics.Canvas(bitmap))
                val orientation = if (landscape) "landscape" else "portrait"
                java.io.File(activity.cacheDir, "font-editor-$orientation-$scale.png").outputStream().use {
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                bitmap.recycle()
                previewDialog.dismiss()
            }

            // Verify the same settings survive the inflater factory that launcher rows use.
            isolatedPrefs.fontFamily = "monospace"
            isolatedPrefs.textSizeScale = 1.1f
            isolatedPrefs.homeFontFamily = "serif"
            isolatedPrefs.drawerFontFamily = "sans-serif-light"
            isolatedPrefs.homeTextSizeScale = 0.7f
            isolatedPrefs.drawerTextSizeScale = 1.3f
            isolatedPrefs.fontsLinked = false
            FontHelper.reload(isolatedContext)
            val isolatedInflater = activity.layoutInflater.cloneInContext(isolatedContext)
            for (home in listOf(true, false)) {
                val surfaceInflater = FontHelper.surfaceInflater(isolatedInflater, home)
                val background = android.util.TypedValue()
                check(surfaceInflater.context.theme.resolveAttribute(
                    androidx.appcompat.R.attr.selectableItemBackgroundBorderless, background, true,
                ) && background.resourceId != 0) { "Scoped font context lost its AppCompat ripple theme" }
                surfaceInflater.inflate(if (home) R.layout.fragment_home else R.layout.fragment_app_drawer, null)
            }
            val homeView = FontHelper.surfaceInflater(isolatedInflater, home = true)
                .inflate(R.layout.debug_font_textview, null) as TextView
            val drawerView = FontHelper.surfaceInflater(isolatedInflater, home = false)
                .inflate(R.layout.debug_font_textview, null) as TextView
            check(homeView.typeface == Typeface.create("serif", Typeface.NORMAL)) { "Home should use its scoped family" }
            check(drawerView.typeface == Typeface.create("sans-serif-light", Typeface.NORMAL)) { "Drawer should use its scoped family" }
            check(homeView.textSize < drawerView.textSize) { "Independent surface scales should produce different text sizes" }
            val recycledHomeView = android.view.LayoutInflater.from(homeView.context)
                .inflate(R.layout.debug_font_textview, null) as TextView
            check(recycledHomeView.typeface == homeView.typeface) { "Nested row inflation should preserve the Home font" }
            check(recycledHomeView.textSize == homeView.textSize) { "Nested row inflation should preserve the Home size" }
            val surfaceClock = FontHelper.surfaceInflater(isolatedInflater, home = true)
                .inflate(R.layout.debug_font_textclock, null) as TextClock
            check(surfaceClock.typeface == homeView.typeface) { "Native TextClock should use the scoped Home font" }

            isolatedPrefs.fontsLinked = true
            val linkedDrawer = FontHelper.surfaceInflater(isolatedInflater, home = false)
                .inflate(R.layout.debug_font_textview, null) as TextView
            check(linkedDrawer.typeface == homeView.typeface) { "Linked drawer should follow Home family" }
            check(linkedDrawer.textSize == homeView.textSize) { "Linked drawer should follow Home size" }

            // Old backups/users have sentinel overrides and inherit the original global values.
            isolatedPrefs.fontsLinked = false
            isolatedPrefs.homeFontFamily = "__inherit__"
            isolatedPrefs.drawerFontFamily = "__inherit__"
            isolatedPrefs.homeTextSizeScale = 0f
            isolatedPrefs.drawerTextSizeScale = 0f
            val inheritedView = FontHelper.surfaceInflater(isolatedInflater, home = true)
                .inflate(R.layout.debug_font_textview, null) as TextView
            check(inheritedView.typeface == Typeface.create("monospace", Typeface.NORMAL)) { "Inherited family should use global selection" }
            check(kotlin.math.abs(inheritedView.textSize - homeView.textSize) > 0.1f) { "Inherited size should use global scale" }
        }
    } finally {
        main {
            isolatedContext.getSharedPreferences("font-editor-regression", Context.MODE_PRIVATE)
                .edit().clear().apply()
            FontHelper.reload(activity)
            activity.finish()
        }
        instrumentation.waitForIdleSync()
    }
}
