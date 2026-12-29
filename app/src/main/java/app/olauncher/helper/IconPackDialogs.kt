package app.olauncher.helper

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.RadioGroup
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.core.view.doOnPreDraw
import android.widget.TextView
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.core.view.ViewCompat
import app.olauncher.R
import app.olauncher.databinding.DialogIconPackHelpBinding
import app.olauncher.databinding.DialogIconPackPickerBinding

internal object IconPackDialogs {
    private fun preparePanel(context: Context, root: View, title: TextView, scroll: View, actions: List<TextView>) {
        fun fonts(view: View) {
            if (view is TextView) FontHelper.applyTo(view)
            if (view is ViewGroup) for (i in 0 until view.childCount) fonts(view.getChildAt(i))
        }
        fonts(root)
        root.clipToOutline = true
        ViewCompat.setAccessibilityHeading(title, true)
        if (context.resources.configuration.screenHeightDp < 400) {
            title.textSize = 14f
            root.setPadding(12.dpToPx(), 10.dpToPx(), 12.dpToPx(), 10.dpToPx())
            (scroll.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin = 6.dpToPx()
            for (action in actions) {
                action.textSize = 13f
                action.minHeight = 36.dpToPx()
                action.setPadding(12.dpToPx(), 6.dpToPx(), 12.dpToPx(), 6.dpToPx())
                (action.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin = 4.dpToPx()
            }
        }
    }

    private fun dialog(context: Context, root: View, onBack: () -> Boolean): Dialog {
        return ComponentDialog(context).apply {
            onBackPressedDispatcher.addCallback { if (!onBack()) cancel() }
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(root)
            setCanceledOnTouchOutside(true)
            window?.apply {
                setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
                decorView.setPadding(0, 0, 0, 0)
                setGravity(Gravity.CENTER)
                attributes = attributes.apply {
                    gravity = Gravity.CENTER
                    y = 0
                }
            }
            setOnShowListener {
                val config = context.resources.configuration
                val density = context.resources.displayMetrics.density
                val width = (minOf(380, config.screenWidthDp - 32).coerceAtLeast(1) * density).toInt()
                val height = (minOf(560, config.screenHeightDp - 32).coerceAtLeast(1) * density).toInt()
                window?.setGravity(Gravity.CENTER)
                window?.setLayout(width, height)
            }
        }
    }

    fun populateOptions(dialog: Dialog, options: RadioGroup, packs: List<InstalledIconPacks.Pack>,
                        selected: String, onSelected: (String) -> Unit) {
        val context = options.context
        options.removeAllViews()
        val entries = listOf(InstalledIconPacks.Pack("", context.getString(R.string.icon_pack_default))) + packs
        for (pack in entries) {
            val row = AppCompatRadioButton(context).apply {
                id = View.generateViewId()
                text = pack.label
                textSize = 16f
                FontHelper.applyTo(this)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(context.getColorFromAttr(R.attr.primaryColor))
                buttonTintList = ColorStateList.valueOf(context.getColorFromAttr(R.attr.primaryColor))
                minHeight = 52.dpToPx()
                setPaddingRelative(8.dpToPx(), 12.dpToPx(), 8.dpToPx(), 12.dpToPx())
                if (pack.packageName.isEmpty()) {
                    val leaf = ContextCompat.getDrawable(context, R.drawable.ic_sc_leaf)?.mutate()?.apply {
                        setTint(context.getColorFromAttr(R.attr.primaryColor))
                        setBounds(0, 0, 20.dpToPx(), 20.dpToPx())
                    }
                    setCompoundDrawablesRelative(leaf, null, null, null)
                    compoundDrawablePadding = 10.dpToPx()
                } else {
                    compoundDrawablePadding = 12.dpToPx()
                }
                setOnClickListener { onSelected(pack.packageName); dialog.dismiss() }
            }
            options.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (pack.packageName == selected) options.check(row.id)
        }
    }

    fun updatePacks(dialog: Dialog, packs: List<InstalledIconPacks.Pack>, selected: String,
                    onSelected: (String) -> Unit) {
        val options = dialog.findViewById<RadioGroup>(R.id.packOptions) ?: return
        populateOptions(dialog, options, packs, selected, onSelected)
    }

    fun chooser(context: Context, packs: List<InstalledIconPacks.Pack>, selected: String,
                onSelected: (String) -> Unit, onCreate: () -> Unit): Dialog {
        val content = DialogIconPackPickerBinding.inflate(LayoutInflater.from(context))
        preparePanel(context, content.root, content.packTitle, content.packScroll, listOf(content.packGithub))
        val host = FrameLayout(context).apply {
            addView(content.root, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        var help: DialogIconPackHelpBinding? = null
        fun showChooser() {
            help?.root?.visibility = View.GONE
            content.root.visibility = View.VISIBLE
            content.packHelp.requestFocus()
        }
        val dialog = dialog(context, host) {
            if (help?.root?.visibility == View.VISIBLE) { showChooser(); true } else false
        }
        fun prepareHelp(): DialogIconPackHelpBinding = help ?: run {
            val page = DialogIconPackHelpBinding.inflate(LayoutInflater.from(context))
            preparePanel(context, page.root, page.packHelpTitle, page.packHelpScroll, listOf(page.packHelpGithub))
            page.root.visibility = View.GONE
            page.packHelpBack.setOnClickListener { showChooser() }
            page.packHelpGithub.setOnClickListener { dialog.dismiss(); onCreate() }
            host.addView(page.root, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            ViewCompat.setAccessibilityPaneTitle(page.root, context.getString(R.string.icon_pack_add))
            help = page
            page
        }
        populateOptions(dialog, content.packOptions, packs, selected, onSelected)
        content.packGithub.setOnClickListener { dialog.dismiss(); onCreate() }
        content.packHelp.setOnClickListener {
            val page = prepareHelp()
            content.root.visibility = View.GONE
            page.root.visibility = View.VISIBLE
            page.packHelpBack.requestFocus()
        }
        // Prepare after the chooser's first frame. The information tap then only
        // swaps panels: no APK discovery, inflation or window transition.
        content.root.doOnPreDraw {
            content.root.post { if (dialog.isShowing) prepareHelp() }
        }
        return dialog
    }
}
