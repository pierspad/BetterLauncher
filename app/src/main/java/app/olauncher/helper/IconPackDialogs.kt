package app.olauncher.helper

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import androidx.core.graphics.drawable.toDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.core.view.ViewCompat
import app.olauncher.R
import app.olauncher.databinding.DialogIconPackHelpBinding
import app.olauncher.databinding.DialogIconPackPickerBinding

internal object IconPackDialogs {
    private fun style(context: Context, root: View, title: TextView, scroll: View, actions: List<TextView>): AlertDialog {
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
        return AlertDialog.Builder(context).setView(root).create().apply {
            window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
            setOnShowListener {
                val config = context.resources.configuration
                val density = context.resources.displayMetrics.density
                val width = (minOf(380, config.screenWidthDp - 32).coerceAtLeast(1) * density).toInt()
                val height = (minOf(560, config.screenHeightDp - 32).coerceAtLeast(1) * density).toInt()
                window?.setLayout(width, height)
            }
        }
    }

    fun chooser(context: Context, packs: List<InstalledIconPacks.Pack>, selected: String,
                onSelected: (String) -> Unit, onCreate: () -> Unit, onInstall: () -> Unit,
                onHelp: () -> Unit): AlertDialog {
        val content = DialogIconPackPickerBinding.inflate(LayoutInflater.from(context))
        val dialog = style(context, content.root, content.packTitle, content.packScroll,
            listOf(content.packGithub, content.packInstall))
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
                compoundDrawablePadding = 12.dpToPx()
                setOnClickListener { onSelected(pack.packageName); dialog.dismiss() }
            }
            content.packOptions.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (pack.packageName == selected) content.packOptions.check(row.id)
        }
        content.packGithub.setOnClickListener { dialog.dismiss(); onCreate() }
        content.packInstall.setOnClickListener { dialog.dismiss(); onInstall() }
        content.packHelp.setOnClickListener { dialog.dismiss(); onHelp() }
        return dialog
    }

    fun help(context: Context, onCreate: () -> Unit): AlertDialog {
        val content = DialogIconPackHelpBinding.inflate(LayoutInflater.from(context))
        val dialog = style(context, content.root, content.packHelpTitle, content.packHelpScroll,
            listOf(content.packHelpGithub, content.packHelpClose))
        content.packHelpGithub.setOnClickListener { dialog.dismiss(); onCreate() }
        content.packHelpClose.setOnClickListener { dialog.dismiss() }
        return dialog
    }
}
