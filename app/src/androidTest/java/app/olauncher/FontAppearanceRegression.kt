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
import androidx.appcompat.widget.SwitchCompat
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
        lateinit var linkedRoot: View
        lateinit var fontGrid: RecyclerView
        main {
            activity.setTheme(R.style.AppTheme)
            val dialog = showFontAppearanceEditor(activity.layoutInflater, prefs, initial) { applied = it }
            val root = dialog.window!!.decorView
            val fontFamilyLabel = checkNotNull(findText(root, activity.getString(R.string.font_family)))
            check(fontFamilyLabel.compoundDrawablesRelative[0] != null) {
                "Font family heading should include its monochrome font icon"
            }
            val unlinkedGroup = checkNotNull(findTag(root, "home-drawer-linked-group")) as LinearLayout
            val unlinkedHome = checkNotNull(findTag(root, "font-surface-tab-1")) as LinearLayout
            val unlinkedDrawer = checkNotNull(findTag(root, "font-surface-tab-2")) as LinearLayout
            check(unlinkedGroup.background is ColorDrawable &&
                (unlinkedGroup.background as ColorDrawable).color == Color.TRANSPARENT) {
                "Unlinked Home and drawer tabs should not share an outline"
            }
            check(unlinkedHome.background !== unlinkedGroup.background && unlinkedDrawer.background !== unlinkedGroup.background) {
                "Unlinked surface tabs should retain separate rounded backgrounds"
            }
            check(unlinkedHome.background is GradientDrawable && unlinkedDrawer.background is GradientDrawable) {
                "Unlinked surface tabs should keep independent rounded button shapes"
            }
            findText(root, activity.getString(android.R.string.cancel))!!.performClick()
            check(applied == null) { "Cancel must discard the font draft" }

            val linkedDialog = showFontAppearanceEditor(activity.layoutInflater, prefs, initial) { applied = it }
            linkedRoot = linkedDialog.window!!.decorView
            findTag(linkedRoot, "font-surface-tab-1")!!.performClick()
            fontGrid = checkNotNull(findTag(linkedRoot, "font-family-grid")) as RecyclerView
            val tabContents = findTag(linkedRoot, "font-surface-tab-1") as LinearLayout
            check(tabContents.orientation == LinearLayout.VERTICAL && tabContents.childCount == 2 &&
                tabContents.gravity == android.view.Gravity.CENTER) {
                "Portrait tab icon and label should form a centered vertical group"
            }
            check(tabContents.getChildAt(0) is android.widget.ImageView && tabContents.getChildAt(1) is TextView) {
                "Surface icon and label should remain grouped and accessible"
            }
            check((fontGrid.layoutManager as GridLayoutManager).spanCount == 2) { "Font choices should use two columns" }
            val fontScale = activity.resources.configuration.fontScale
            val screenHeightDp = activity.resources.configuration.screenHeightDp
            val expectedRows = if (fontScale > 1.25f || screenHeightDp < 640) 3 else 4
            val expectedPitch = if (fontScale > 1.25f) 72 else 54
            check(fontGrid.layoutParams.height == expectedRows * (expectedPitch * activity.resources.displayMetrics.density).toInt()) {
                "Font choices should use a bounded $expectedRows-row viewport"
            }
            check(fontGrid.isVerticalScrollBarEnabled && !fontGrid.isScrollbarFadingEnabled && fontGrid.scrollBarFadeDuration == 0) {
                "Font grid scrollbar should remain visible"
            }
            check(fontGrid.adapter!!.itemCount > expectedRows * 2) { "Remaining fonts should be scrollable in the grid" }
        }
        instrumentation.waitForIdleSync()
        main {
            val selectedHome = checkNotNull(fontGrid.findViewHolderForAdapterPosition(8))
            check(selectedHome.itemView.isSelected) { "Switching to Home should reveal and highlight its current family" }
            fontGrid.scrollToPosition(11) // Cursive is beyond the initially visible rows.
        }
        instrumentation.waitForIdleSync()
        main {
            val cursive = checkNotNull(fontGrid.findViewHolderForAdapterPosition(11))
            check(cursive.itemView is TextView && (cursive.itemView as TextView).text == activity.getString(R.string.font_cursive)) {
                "Scrolled grid row should show the selected font option"
            }
            (cursive.itemView as TextView).performClick()
            (findDescription(linkedRoot, activity.getString(R.string.font_link_surfaces)) as SwitchCompat).performClick()
            val linkedGroup = checkNotNull(findTag(linkedRoot, "home-drawer-linked-group")) as LinearLayout
            val linkedOutline = linkedGroup.background as? GradientDrawable
            check(linkedOutline != null && linkedOutline.cornerRadius > 0f && linkedGroup.paddingLeft > 0) {
                "Linked Home and drawer tabs should share one rounded outside outline"
            }
            check((findTag(linkedRoot, "home-drawer-divider") as View).visibility == View.VISIBLE) {
                "Linked tabs should use a subtle shared seam"
            }
            check((findTag(linkedRoot, "font-surface-tab-1")!!.layoutParams as LinearLayout.LayoutParams).leftMargin == 0 &&
                (findTag(linkedRoot, "font-surface-tab-2")!!.layoutParams as LinearLayout.LayoutParams).leftMargin == 0) {
                "Linked tabs should touch without an inner gap"
            }
            check(findTag(linkedRoot, "font-surface-tab-1")!!.background is android.graphics.drawable.RippleDrawable &&
                findTag(linkedRoot, "font-surface-tab-2")!!.background is android.graphics.drawable.RippleDrawable) {
                "Linked tabs should use square fills under the shared outline"
            }
            findText(linkedRoot, activity.getString(R.string.save))!!.performClick()
            val result = checkNotNull(applied) { "Apply must return the edited draft" }
            check(result.linked) { "Link action should enable linked mode" }
            check(result.homeFamily == "cursive" && result.homeFamily == result.drawerFamily) {
                "Font selection and linked mode should update both surfaces"
            }
            check(result.homeScale == result.drawerScale) { "Linked mode should copy Home size to drawer" }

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
                val drawerTabContainer = checkNotNull(findTag(decor, "font-surface-tab-2"))
                val settingsPosition = positionIn(decor as ViewGroup, settingsTabGroup)
                val homePosition = positionIn(decor, homeTabContainer)
                val drawerPosition = positionIn(decor, drawerTabContainer)
                val horizontalTabs = surfaceRow.orientation == LinearLayout.HORIZONTAL
                if (stacked) {
                    check(!horizontalTabs) { "Large type on a narrow screen should stack surface tabs" }
                    check(settingsPosition[1] < homePosition[1] && homePosition[1] < drawerPosition[1]) {
                        "Tabs should stack on a narrow screen with large text"
                    }
                } else {
                    check(horizontalTabs) { "Tabs should remain horizontal when space permits" }
                    check(settingsPosition[0] < homePosition[0] && homePosition[0] < drawerPosition[0]) {
                        "Tabs should share a horizontal row at $scale/$landscape: ${settingsPosition.toList()}, ${homePosition.toList()}, ${drawerPosition.toList()}"
                    }
                }
                val pairGroup = checkNotNull(findTag(decor, "home-drawer-linked-group")) as LinearLayout
                check(pairGroup.background is GradientDrawable && pairGroup.clipToOutline) {
                    "Linked Home and drawer should share a clipped outside outline across profiles"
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
