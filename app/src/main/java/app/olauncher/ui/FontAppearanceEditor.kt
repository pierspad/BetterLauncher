package app.olauncher.ui

import android.app.Dialog
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import android.view.View
import androidx.appcompat.widget.AppCompatImageButton
import androidx.core.view.ViewCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.appcompat.widget.AppCompatSeekBar
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt
import app.olauncher.R
import app.olauncher.data.Prefs
import app.olauncher.data.DEFAULT_TEXT_SIZE_SCALE
import app.olauncher.helper.FontHelper
import app.olauncher.helper.dpToPx
import app.olauncher.helper.getColorFromAttr

/** Staged typography draft for the settings, home, and drawer surfaces. */
internal data class FontAppearance(
    val settingsFamily: String,
    val homeFamily: String,
    val drawerFamily: String,
    val linked: Boolean,
    val settingsScale: Float,
    val homeScale: Float,
    val drawerScale: Float,
)

internal const val INHERIT_FONT_FAMILY = "__inherit__"

internal fun showFontAppearanceEditor(
    inflater: LayoutInflater,
    prefs: Prefs,
    initial: FontAppearance = FontAppearance(
        settingsFamily = prefs.fontFamily,
        homeFamily = prefs.homeFontFamily,
        drawerFamily = prefs.drawerFontFamily,
        linked = prefs.fontsLinked,
        settingsScale = prefs.textSizeScale,
        homeScale = prefs.homeTextSizeScale,
        drawerScale = prefs.drawerTextSizeScale,
    ),
    onManageCustomFont: ((FontAppearance) -> Unit)? = null,
    onApply: (FontAppearance) -> Unit,
): Dialog {
    val context = inflater.context
    val primary = context.getColorFromAttr(R.attr.primaryColor)
    val selectedText = ContextCompat.getColor(context, R.color.dialogActionText)
    val density = context.resources.displayMetrics.density
    fun dp(value: Int) = (value * density).toInt()

    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20))
        setBackgroundResource(R.drawable.rounded_dialog_surface)
    }
    val heading = TextView(context).apply {
        setText(R.string.font_appearance)
        setTextColor(primary)
        textSize = 20f
        typeface = Typeface.create(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
        FontHelper.applyTo(this)
    }
    root.addView(heading, LinearLayout.LayoutParams(-1, -2))

    val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val preview = LinearLayout(context).apply {
        orientation = if (isLandscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(12))
        minimumHeight = dp(56)
        tag = "font-preview"
        setBackgroundResource(R.drawable.rounded_settings_search)
    }
    val previewText = TextView(context).apply {
        text = context.getString(R.string.app_name)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(primary)
        textSize = 22f
        gravity = Gravity.CENTER
    }
    preview.addView(previewText, LinearLayout.LayoutParams(-1, -2))
    root.addView(preview, LinearLayout.LayoutParams(-1, -2).apply {
        topMargin = dp(8)
    })

    val options = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    var draft = if (initial.homeFamily == INHERIT_FONT_FAMILY && initial.homeScale == 0f) initial
        else initial.copy(homeFamily = initial.homeFamily.let { if (it == INHERIT_FONT_FAMILY) initial.settingsFamily else it },
            homeScale = initial.homeScale.let { if (it == 0f) initial.settingsScale else it })
    var activeSurface = 0 // settings, launcher (home and drawer)
    fun followsSettings() = draft.homeFamily == INHERIT_FONT_FAMILY && draft.homeScale == 0f
    val refreshers = mutableListOf<() -> Unit>()
    var refreshFontGrid: (() -> Unit)? = null
    fun selectedFamily() = when (activeSurface) {
        0 -> draft.settingsFamily
        1 -> if (draft.homeFamily == INHERIT_FONT_FAMILY) draft.settingsFamily else draft.homeFamily
        else -> if (draft.drawerFamily == INHERIT_FONT_FAMILY) draft.settingsFamily else draft.drawerFamily
    }
    fun selectedScaleRaw() = when (activeSurface) {
        0 -> draft.settingsScale
        1 -> draft.homeScale
        else -> draft.drawerScale
    }
    fun selectedScale() = selectedScaleRaw().let { if (it == 0f) draft.settingsScale else it }
    fun selectedTypeface(family: String): Typeface = when {
        family.isBlank() -> Typeface.DEFAULT
        family.startsWith("custom:") -> runCatching {
            prefs.customFontPath.takeIf { it.isNotBlank() }?.let(Typeface::createFromFile)
        }.getOrNull() ?: Typeface.DEFAULT
        else -> runCatching { Typeface.create(family, Typeface.NORMAL) }.getOrDefault(Typeface.DEFAULT)
    }
    fun updatePreviewScale(scale: Float) {
        val configuration = Configuration(context.resources.configuration).apply { fontScale = scale }
        val previewContext = context.createConfigurationContext(configuration)
        previewText.setTextSize(
            TypedValue.COMPLEX_UNIT_PX,
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22f, previewContext.resources.displayMetrics),
        )
    }
    fun render() {
        previewText.typeface = selectedTypeface(selectedFamily())
        updatePreviewScale(selectedScale())
        refreshers.forEach { it() }
        refreshFontGrid?.invoke()
    }
    fun label(resId: Int, top: Int = 12) = TextView(context).apply {
        setText(resId)
        setTextColor(primary)
        textSize = 14f
        setPadding(0, dp(top), 0, dp(5))
        FontHelper.applyTo(this)
    }

    // Surface tabs stay horizontal at normal sizes. With large accessibility text on a
    // narrow screen they become full-width rows, avoiding clipped labels and tiny targets.
    val stackedSurfaces = context.resources.configuration.fontScale > 1.3f &&
        context.resources.configuration.screenWidthDp < 480
    val iconsAboveTabs = !stackedSurfaces && !isLandscape
    val surfaces = LinearLayout(context).apply {
        orientation = if (stackedSurfaces) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        isBaselineAligned = false
        contentDescription = context.getString(R.string.font_surface)
        tag = "font-surface-tabs"
    }
    root.addView(surfaces, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    var scrollToSelectedFont: (() -> Unit)? = null
    data class SurfaceTab(val surface: Int, val button: LinearLayout, val label: TextView, val icon: ImageView)
    val surfaceButtons = listOf(
        Triple(R.string.font_settings, R.drawable.ic_font, 0),
        Triple(R.string.font_launcher, R.drawable.ic_sc_home, 1),
    ).map { (labelRes, iconRes, surface) ->
        val label = TextView(context).apply {
            setText(labelRes)
            setTextColor(primary)
            gravity = Gravity.CENTER
            textSize = 14f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            FontHelper.applyTo(this)
            tag = "font-surface-label-$surface"
        }
        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(primary)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            tag = "font-surface-icon-$surface"
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                if (iconsAboveTabs) bottomMargin = dp(4) else marginEnd = dp(4)
            }
        }
        val button = LinearLayout(context).apply {
            orientation = if (iconsAboveTabs) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isBaselineAligned = false
            minimumHeight = dp(if (iconsAboveTabs) 72 else 54)
            setPadding(dp(4))
            setBackgroundResource(R.drawable.rounded_settings_search)
            contentDescription = context.getString(labelRes)
            tag = "font-surface-tab-$surface"
            isFocusable = true
            isClickable = true
            addView(icon)
            addView(label, LinearLayout.LayoutParams(-2, -2))
            setOnClickListener {
                if (surface == 1 && followsSettings()) return@setOnClickListener
                activeSurface = surface
                render()
                scrollToSelectedFont?.invoke()
            }
        }
        SurfaceTab(surface, button, label, icon)
    }
    val linkLock = AppCompatImageButton(context).apply {
        tag = "font-link-lock"
        contentDescription = context.getString(R.string.font_follow_settings)
        setPadding(dp(10))
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        isFocusable = true
        setOnClickListener {
            draft = if (!followsSettings()) draft.copy(homeFamily = INHERIT_FONT_FAMILY,
                drawerFamily = INHERIT_FONT_FAMILY, homeScale = 0f, drawerScale = 0f, linked = true)
            else draft.copy(homeFamily = draft.settingsFamily, drawerFamily = draft.settingsFamily,
                homeScale = draft.settingsScale, drawerScale = draft.settingsScale, linked = true)
            if (followsSettings()) activeSurface = 0
            render()
            scrollToSelectedFont?.invoke()
        }
    }
    ViewCompat.setAccessibilityDelegate(linkLock, object : AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = "android.widget.Switch"
            info.isCheckable = true
            info.isChecked = followsSettings()
        }
    })
    surfaceButtons.forEach { tab ->
        if (tab.surface == 1) {
            surfaces.addView(linkLock, LinearLayout.LayoutParams(dp(48), dp(56)).apply {
                gravity = Gravity.CENTER
                setMargins(dp(4), dp(2), dp(4), dp(2))
            })
        }
        surfaces.addView(tab.button, (if (stackedSurfaces) LinearLayout.LayoutParams(-1, -2)
            else LinearLayout.LayoutParams(0, -2, 1f)).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
    }
    refreshers += {
        surfaceButtons.forEach { tab ->
            val selected = tab.surface == activeSurface
            val enabled = tab.surface == 0 || !followsSettings()
            tab.button.isSelected = selected
            tab.button.isEnabled = enabled
            tab.button.alpha = if (enabled) 1f else 0.4f
            tab.label.isEnabled = enabled
            tab.icon.isEnabled = enabled
            tab.label.setTextColor(if (selected) selectedText else primary)
            tab.icon.setColorFilter(if (selected) selectedText else primary)
            tab.button.setBackgroundResource(if (selected) R.drawable.dialog_primary_action
                else R.drawable.rounded_settings_search)
        }
        linkLock.isSelected = followsSettings()
        linkLock.setImageResource(if (followsSettings()) R.drawable.ic_lock else R.drawable.ic_lock_open)
        linkLock.setColorFilter(if (followsSettings()) selectedText else primary)
        linkLock.setBackgroundResource(if (followsSettings()) R.drawable.dialog_primary_action
            else R.drawable.rounded_settings_search)
    }

    val scroll = NestedScrollView(context).apply { isFillViewport = false }
    scroll.addView(options)
    root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(4) })

    val fonts = listOf(
        "" to R.string.font_system_default,
        "sans-serif" to R.string.font_sans_serif,
        "sans-serif-thin" to R.string.font_sans_serif_thin,
        "sans-serif-light" to R.string.font_sans_serif_light,
        "sans-serif-medium" to R.string.font_sans_serif_medium,
        "sans-serif-black" to R.string.font_sans_serif_black,
        "sans-serif-condensed" to R.string.font_sans_serif_condensed,
        "sans-serif-smallcaps" to R.string.font_sans_serif_smallcaps,
        "serif" to R.string.font_serif,
        "monospace" to R.string.font_monospace,
        "casual" to R.string.font_casual,
        "cursive" to R.string.font_cursive,
    )
    val customFamily = listOf(draft.settingsFamily, draft.homeFamily, draft.drawerFamily)
        .firstOrNull { it.startsWith("custom:") }
        ?: if (prefs.customFontPath.isNotBlank() && java.io.File(prefs.customFontPath).isFile) {
            "custom:" + java.io.File(prefs.customFontPath).nameWithoutExtension
        } else null
    val fontChoices = if (customFamily != null) fonts + (customFamily to R.string.font_custom_current) else fonts
    val familySection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    options.addView(familySection)
    familySection.setBackgroundResource(R.drawable.rounded_settings_search)
    familySection.setPadding(dp(8), 0, dp(8), dp(4))
    familySection.addView(label(R.string.font_family).apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_font, 0, 0, 0)
        compoundDrawablePadding = dp(8)
        compoundDrawablesRelative.firstOrNull()?.setTint(primary)
    })
    val configuredRows = 3
    val gridRowPitchDp = if (context.resources.configuration.fontScale > 1.25f) 72 else 54
    // XML initializes the platform ScrollBarDrawable before enabling a nonfading bar.
    // Enabling scrollbars only through setters leaves it null on some MIUI versions.
    val gridRowPitchPx = dp(gridRowPitchDp)
    val familyGrid = (inflater.inflate(R.layout.view_font_grid, familySection, false) as RecyclerView).apply {
        tag = "font-family-grid"
        contentDescription = context.getString(R.string.font_family)
        layoutManager = GridLayoutManager(context, 2)
        isNestedScrollingEnabled = false
        isVerticalScrollBarEnabled = true
        scrollBarFadeDuration = 0
        isScrollbarFadingEnabled = false
        scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        setHasFixedSize(true)
        itemAnimator = null
    }
    familySection.addView(familyGrid, LinearLayout.LayoutParams(-1, configuredRows * gridRowPitchPx))
    familyGrid.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
        override fun onInterceptTouchEvent(rv: RecyclerView, event: android.view.MotionEvent): Boolean {
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_MOVE ->
                    rv.parent?.requestDisallowInterceptTouchEvent(true)
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                    rv.parent?.requestDisallowInterceptTouchEvent(false)
            }
            return false
        }
    })
    lateinit var fontAdapter: RecyclerView.Adapter<*>
    fontAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = fontChoices.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val item = TextView(context).apply {
                gravity = Gravity.CENTER
                textSize = 14f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(5))
                isFocusable = true
            }
            return object : RecyclerView.ViewHolder(item) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val (family, labelRes) = fontChoices[position]
            val item = holder.itemView as TextView
            item.tag = family
            item.setText(labelRes)
            item.typeface = selectedTypeface(family)
            item.isSelected = family == selectedFamily()
            item.setBackgroundResource(if (item.isSelected) R.drawable.dialog_primary_action
                else R.drawable.rounded_settings_search)
            item.setTextColor(if (item.isSelected) selectedText else primary)
            holder.itemView.layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, gridRowPitchPx - 2 * dp(1),
            ).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) }
            item.isEnabled = activeSurface == 0 || !followsSettings()
            item.setOnClickListener {
                if (activeSurface > 0 && followsSettings()) return@setOnClickListener
                draft = when (activeSurface) {
                    0 -> draft.copy(settingsFamily = family)
                    1 -> draft.copy(homeFamily = family, drawerFamily = family, linked = true)
                    else -> if (draft.linked) draft.copy(homeFamily = family, drawerFamily = family)
                        else draft.copy(drawerFamily = family)
                }
                render()
            }
        }
    }
    familyGrid.adapter = fontAdapter
    var highlightedFamily = selectedFamily()
    refreshFontGrid = {
        val family = selectedFamily()
        if (family != highlightedFamily) {
            val previous = fontChoices.indexOfFirst { it.first == highlightedFamily }
            val next = fontChoices.indexOfFirst { it.first == family }
            highlightedFamily = family
            listOf(previous, next).filter { it >= 0 }.distinct().forEach { fontAdapter.notifyItemChanged(it) }
        }
    }
    scrollToSelectedFont = {
        val selectedPosition = fontChoices.indexOfFirst { it.first == selectedFamily() }
        val manager = familyGrid.layoutManager as GridLayoutManager
        if (selectedPosition >= 0 && (manager.findFirstVisibleItemPosition() == RecyclerView.NO_POSITION ||
                selectedPosition < manager.findFirstVisibleItemPosition() ||
                selectedPosition > manager.findLastVisibleItemPosition())) {
            familyGrid.scrollToPosition(selectedPosition)
        }
    }

    lateinit var dialog: Dialog
    if (onManageCustomFont != null) {
        val manage = TextView(context).apply {
            setText(R.string.font_manage_custom)
            setTextColor(primary)
            textSize = 13f
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            setPadding(dp(10))
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_sc_upload, 0, 0, 0)
            compoundDrawablePadding = dp(8)
            setBackgroundResource(android.util.TypedValue().also {
                context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
            }.resourceId)
            FontHelper.applyTo(this)
            compoundDrawablesRelative.firstOrNull()?.setTint(primary)
        }
        familySection.addView(manage, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        manage.setOnClickListener {
            dialog.dismiss()
            onManageCustomFont(draft)
        }
    }

    val sizeSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    options.addView(sizeSection)
    sizeSection.addView(label(R.string.font_size).apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_text_size, 0, 0, 0)
        compoundDrawablePadding = dp(8)
        compoundDrawablesRelative.firstOrNull()?.setTint(primary)
    })
    val sizeValue = TextView(context).apply {
        setTextColor(primary)
        textSize = 14f
        gravity = Gravity.CENTER
        FontHelper.applyTo(this)
    }
    sizeSection.addView(sizeValue)
    val sizeBar = AppCompatSeekBar(context).apply {
        max = 10
        contentDescription = context.getString(R.string.font_size)
        tickMark = ContextCompat.getDrawable(context, R.drawable.font_size_tick)?.mutate()?.apply {
            setTint(primary)
        }
    }
    sizeSection.addView(sizeBar, LinearLayout.LayoutParams(-1, -2))
    val inheritButton = TextView(context).apply {
        setText(R.string.reset_to_default)
        tag = "font-reset"
        setTextColor(primary)
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setBackgroundResource(R.drawable.rounded_settings_search)
        FontHelper.applyTo(this)
        setOnClickListener {
            draft = if (activeSurface == 0) draft.copy(settingsFamily = "", settingsScale = DEFAULT_TEXT_SIZE_SCALE)
                else draft.copy(homeFamily = "", drawerFamily = "", homeScale = DEFAULT_TEXT_SIZE_SCALE, drawerScale = DEFAULT_TEXT_SIZE_SCALE, linked = true)
            render()
        }
    }
    options.addView(inheritButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    sizeBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
            val scale = 0.5f + progress * 0.1f
            if (fromUser) draft = when (activeSurface) {
                0 -> draft.copy(settingsScale = scale)
                1 -> draft.copy(homeScale = scale, drawerScale = scale, linked = true)
                else -> if (draft.linked) draft.copy(homeScale = scale, drawerScale = scale)
                    else draft.copy(drawerScale = scale)
            }
            val value = selectedScale()
            sizeValue.text = context.getString(R.string.font_scale_percent, (value * 100).roundToInt())
            sizeBar.contentDescription = "${context.getString(R.string.font_size)}, ${sizeValue.text}"
            updatePreviewScale(value)
        }
        override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
        override fun onStopTrackingTouch(seekBar: SeekBar?) { render() }
    })
    refreshers += {
        val inherited = selectedFamily().isBlank() && selectedScale() == DEFAULT_TEXT_SIZE_SCALE
        val value = selectedScale()
        sizeBar.progress = ((value - 0.5f) * 10).roundToInt().coerceIn(0, 10)
        sizeValue.text = context.getString(R.string.font_scale_percent, (value * 100).roundToInt())
        sizeBar.contentDescription = "${context.getString(R.string.font_size)}, ${sizeValue.text}"
        inheritButton.isVisible = true
        inheritButton.isSelected = inherited
        inheritButton.setBackgroundResource(if (inherited) R.drawable.dialog_primary_action
            else R.drawable.rounded_settings_search)
        inheritButton.setTextColor(if (inherited) selectedText else primary)
    }

    val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    val cancel = TextView(context).apply {
        setText(android.R.string.cancel)
        setTextColor(primary)
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(6))
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_close, 0, 0, 0)
        compoundDrawablePadding = dp(5)
        setBackgroundResource(R.drawable.rounded_settings_search)
        FontHelper.applyTo(this)
        compoundDrawablesRelative.firstOrNull()?.setTint(primary)
    }
    val save = TextView(context).apply {
        setText(R.string.save)
        setTextColor(selectedText)
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(6))
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_check, 0, 0, 0)
        compoundDrawablePadding = dp(5)
        setBackgroundResource(R.drawable.dialog_primary_action)
        FontHelper.applyTo(this)
        compoundDrawablesRelative.firstOrNull()?.setTint(selectedText)
    }
    actions.addView(cancel, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
    actions.addView(save, LinearLayout.LayoutParams(0, -2, 1f))
    root.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

    if (isLandscape) {
        // Keep the targets, lock and actions available on short screens.
        // The preview scrolls with the font controls when vertical space is scarce.
        root.removeView(preview)
        options.addView(preview, 0, LinearLayout.LayoutParams(-1, -2))
    }
    render()
    scrollToSelectedFont?.invoke()
    dialog = Dialog(context)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setContentView(root)
    dialog.window?.setBackgroundDrawable(InsetDrawable(Color.TRANSPARENT.toDrawable(), 10.dpToPx()))
    cancel.setOnClickListener { dialog.dismiss() }
    save.setOnClickListener { onApply(draft.copy(drawerFamily = draft.homeFamily, drawerScale = draft.homeScale, linked = true)); dialog.dismiss() }
    dialog.show()
    dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    return dialog
}
