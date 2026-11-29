package app.olauncher.ui

import android.app.Dialog
import android.content.res.Configuration
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.InsetDrawable
import android.content.res.ColorStateList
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
import androidx.appcompat.widget.SwitchCompat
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
    root.addView(preview, LinearLayout.LayoutParams(-1, dp(if (isLandscape) 64 else 96)).apply {
        topMargin = dp(8)
    })

    val options = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    var draft = initial
    var activeSurface = 0 // settings, home, drawer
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
        Triple(R.string.font_home, R.drawable.ic_sc_home, 1),
        Triple(R.string.font_drawer, R.drawable.ic_sc_grid, 2),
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
                activeSurface = surface
                render()
                scrollToSelectedFont?.invoke()
            }
        }
        SurfaceTab(surface, button, label, icon)
    }
    val settingsTab = surfaceButtons.first { it.surface == 0 }
    val homeTab = surfaceButtons.first { it.surface == 1 }
    val drawerTab = surfaceButtons.first { it.surface == 2 }
    val homeDrawerGroup = LinearLayout(context).apply {
        orientation = if (stackedSurfaces) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        isBaselineAligned = false
        tag = "home-drawer-linked-group"
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    val linkedDivider = View(context).apply {
        setBackgroundColor(ColorUtils.setAlphaComponent(
            context.getColorFromAttr(R.attr.cardStrokeColor), 110,
        ))
        tag = "home-drawer-divider"
    }
    homeDrawerGroup.addView(homeTab.button, if (stackedSurfaces) LinearLayout.LayoutParams(-1, -2)
        else LinearLayout.LayoutParams(0, -2, 1f))
    homeDrawerGroup.addView(linkedDivider, if (stackedSurfaces) LinearLayout.LayoutParams(-1, 0)
        else LinearLayout.LayoutParams(0, -1))
    homeDrawerGroup.addView(drawerTab.button, if (stackedSurfaces) LinearLayout.LayoutParams(-1, -2)
        else LinearLayout.LayoutParams(0, -2, 1f))

    surfaces.addView(settingsTab.button, (if (stackedSurfaces) LinearLayout.LayoutParams(-1, -2)
        else LinearLayout.LayoutParams(0, -2, 1f)).apply {
        setMargins(dp(2), dp(2), if (stackedSurfaces) dp(2) else dp(6), dp(if (stackedSurfaces) 6 else 2))
    })
    surfaces.addView(homeDrawerGroup, (if (stackedSurfaces) LinearLayout.LayoutParams(-1, -2)
        else LinearLayout.LayoutParams(0, -2, 2f)).apply {
        setMargins(if (stackedSurfaces) dp(2) else 0, dp(2), dp(2), dp(2))
    })
    refreshers += {
        surfaceButtons.forEach { tab ->
            val selected = tab.surface == activeSurface
            tab.button.isSelected = selected
            tab.label.setTextColor(if (selected) selectedText else primary)
            tab.icon.setColorFilter(if (selected) selectedText else primary)
            if (draft.linked && tab.surface != 0) {
                val fill = if (selected) ContextCompat.getColor(context, R.color.dialogActionSurface)
                    else context.getColorFromAttr(R.attr.primaryShadeColor)
                tab.button.background = RippleDrawable(
                    ColorStateList.valueOf(ContextCompat.getColor(context, R.color.dialogActionRipple)),
                    fill.toDrawable(), null,
                )
                (tab.button.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
                    params.setMargins(0, 0, 0, 0)
                    tab.button.layoutParams = params
                }
            } else {
                tab.button.setBackgroundResource(if (selected) R.drawable.dialog_primary_action
                    else R.drawable.rounded_settings_search)
                (tab.button.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
                    if (tab.surface == 0) {
                        params.setMargins(dp(2), dp(2), if (stackedSurfaces) dp(2) else dp(6), dp(if (stackedSurfaces) 6 else 2))
                    } else {
                        params.setMargins(dp(2), dp(2), dp(2), dp(2))
                    }
                    tab.button.layoutParams = params
                }
            }
        }
        linkedDivider.isVisible = draft.linked
        if (draft.linked) {
            homeDrawerGroup.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(context.getColorFromAttr(R.attr.primaryShadeColor))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), context.getColorFromAttr(R.attr.cardStrokeColor))
            }
            homeDrawerGroup.setPadding(dp(1), dp(1), dp(1), dp(1))
            homeDrawerGroup.clipToOutline = true
            val params = linkedDivider.layoutParams as LinearLayout.LayoutParams
            if (stackedSurfaces) params.height = dp(1) else params.width = dp(1)
            linkedDivider.layoutParams = params
        } else {
            homeDrawerGroup.background = Color.TRANSPARENT.toDrawable()
            homeDrawerGroup.setPadding(0, 0, 0, 0)
            homeDrawerGroup.clipToOutline = false
            linkedDivider.layoutParams = if (stackedSurfaces) LinearLayout.LayoutParams(-1, 0)
                else LinearLayout.LayoutParams(0, -1)
        }
    }

    // One explicit switch controls the existing Home/drawer linked state. The Settings
    // surface remains independently configurable.
    val linkRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(56)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        setBackgroundResource(R.drawable.rounded_settings_search)
    }
    val linkLabel = TextView(context).apply {
        setText(R.string.font_same_for_both)
        setTextColor(primary)
        textSize = 14f
        FontHelper.applyTo(this)
    }
    val linkSwitch = SwitchCompat(context).apply {
        contentDescription = context.getString(R.string.font_link_surfaces)
        isFocusable = true
    }
    linkRow.addView(linkLabel, LinearLayout.LayoutParams(0, -2, 1f).apply {
        marginEnd = dp(8)
    })
    linkRow.addView(linkSwitch, LinearLayout.LayoutParams(-2, -2))
    root.addView(linkRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
    linkRow.setOnClickListener { linkSwitch.isChecked = !linkSwitch.isChecked }
    linkSwitch.setOnCheckedChangeListener { _, checked ->
        if (checked != draft.linked) {
            draft = if (checked) {
                val family = selectedFamily().takeIf { activeSurface != 0 }
                    ?: if (draft.homeFamily == INHERIT_FONT_FAMILY) draft.settingsFamily else draft.homeFamily
                val scale = if (activeSurface == 2) draft.drawerScale else draft.homeScale
                draft.copy(homeFamily = family, drawerFamily = family,
                    homeScale = scale, drawerScale = scale, linked = true)
            } else draft.copy(linked = false)
            render()
            scrollToSelectedFont?.invoke()
        }
    }
    refreshers += {
        if (linkSwitch.isChecked != draft.linked) linkSwitch.isChecked = draft.linked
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
    familySection.addView(label(R.string.font_family).apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_font, 0, 0, 0)
        compoundDrawablePadding = dp(8)
        compoundDrawablesRelative.firstOrNull()?.setTint(primary)
    })
    val configuredRows = if (context.resources.configuration.fontScale > 1.25f ||
        context.resources.configuration.screenHeightDp < 640) 3 else 4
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
            item.setOnClickListener {
                draft = when (activeSurface) {
                    0 -> draft.copy(settingsFamily = family)
                    1 -> if (draft.linked) draft.copy(homeFamily = family, drawerFamily = family)
                        else draft.copy(homeFamily = family)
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
        setText(R.string.font_size_follow_settings)
        setTextColor(primary)
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setBackgroundResource(R.drawable.rounded_settings_search)
        FontHelper.applyTo(this)
        setOnClickListener {
            draft = when (activeSurface) {
                0 -> draft
                1 -> if (draft.linked) draft.copy(homeScale = 0f, drawerScale = 0f)
                    else draft.copy(homeScale = 0f)
                else -> if (draft.linked) draft.copy(homeScale = 0f, drawerScale = 0f)
                    else draft.copy(drawerScale = 0f)
            }
            render()
        }
    }
    sizeSection.addView(inheritButton)
    sizeBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
            val scale = 0.5f + progress * 0.1f
            if (fromUser) draft = when (activeSurface) {
                0 -> draft.copy(settingsScale = scale)
                1 -> if (draft.linked) draft.copy(homeScale = scale, drawerScale = scale)
                    else draft.copy(homeScale = scale)
                else -> if (draft.linked) draft.copy(homeScale = scale, drawerScale = scale)
                    else draft.copy(drawerScale = scale)
            }
            val value = selectedScale()
            sizeValue.text = context.getString(R.string.font_size_format, value)
            sizeBar.contentDescription = "${context.getString(R.string.font_size)}, ${sizeValue.text}"
            updatePreviewScale(value)
        }
        override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
        override fun onStopTrackingTouch(seekBar: SeekBar?) { render() }
    })
    refreshers += {
        val inherited = activeSurface > 0 && selectedScaleRaw() == 0f
        val value = selectedScale()
        sizeBar.progress = ((value - 0.5f) * 10).roundToInt().coerceIn(0, 10)
        sizeValue.text = context.getString(R.string.font_size_format, value)
        sizeBar.contentDescription = "${context.getString(R.string.font_size)}, ${sizeValue.text}"
        inheritButton.isVisible = activeSurface > 0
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
        // Keep the target tabs and actions available on short screens; the preview
        // and link setting scroll with the font controls when vertical space is scarce.
        root.removeView(preview)
        options.addView(preview, 0, LinearLayout.LayoutParams(-1, -2))
        root.removeView(linkRow)
        options.addView(linkRow, 1, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
    }
    render()
    scrollToSelectedFont?.invoke()
    dialog = Dialog(context)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setContentView(root)
    dialog.window?.setBackgroundDrawable(InsetDrawable(Color.TRANSPARENT.toDrawable(), 10.dpToPx()))
    cancel.setOnClickListener { dialog.dismiss() }
    save.setOnClickListener { onApply(draft); dialog.dismiss() }
    dialog.show()
    dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    return dialog
}
