package app.olauncher.helper

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatCheckedTextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.fragment.app.FragmentActivity
import app.olauncher.R
import app.olauncher.data.Folder
import app.olauncher.databinding.DialogFolderProtectionBinding

object FolderProtectionUi {
    fun icon(protected: Boolean, unlocked: Boolean): Int = when {
        !protected -> R.drawable.ic_sc_folder
        unlocked -> R.drawable.ic_folder_unlocked
        else -> R.drawable.ic_folder_locked
    }

    fun createHideAppsSwitch(
        context: Context,
        checked: Boolean,
        onChanged: (Boolean) -> Unit,
    ): SwitchCompat = SwitchCompat(context).apply {
        text = context.getString(R.string.folder_hide_locked_apps)
        textSize = 16f
        FontHelper.applyTo(this)
        val color = context.getColorFromAttr(R.attr.primaryColor)
        setTextColor(color)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        minimumHeight = 52.dpToPx()
        setPaddingRelative(10.dpToPx(), 8.dpToPx(), 10.dpToPx(), 8.dpToPx())
        val background = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, background, true)
        setBackgroundResource(background.resourceId)
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_hide)?.mutate()?.apply {
            setTint(color)
            setBounds(0, 0, 20.dpToPx(), 20.dpToPx())
        }
        setCompoundDrawablesRelative(drawable, null, null, null)
        compoundDrawablePadding = 14.dpToPx()
        thumbTintList = ContextCompat.getColorStateList(context, R.color.switch_thumb)
        trackTintList = ContextCompat.getColorStateList(context, R.color.switch_track)
        switchPadding = 12.dpToPx()
        isChecked = checked
        setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
    }

    fun createDialog(activity: FragmentActivity, folder: Folder, onConfirm: (Int) -> Unit): AlertDialog =
        createDialog(activity, folder) { minutes, _ -> onConfirm(minutes) }

    fun createDialog(activity: FragmentActivity, folder: Folder, onConfirm: (Int, Boolean) -> Unit): AlertDialog {
        val content = DialogFolderProtectionBinding.inflate(activity.layoutInflater)
        content.folderName.text = folder.name
        listOf(content.protectionTitle, content.folderName, content.hideAppsWhenLocked, content.protectButton, content.cancelButton)
            .forEach { FontHelper.applyTo(it) }
        ViewCompat.setAccessibilityHeading(content.protectionTitle, true)
        val dialog = AlertDialog.Builder(activity).setView(content.root).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        content.protectionScroll.clipToOutline = true
        val values = listOf(1, 5, 15, 0)
        val labels = listOf(R.string.folder_one_minute, R.string.folder_five_minutes,
            R.string.folder_fifteen_minutes, R.string.folder_until_screen_off)
        var selected = folder.unlockMinutes.takeIf { it in values } ?: 5
        var hideApps = folder.hideAppsWhenLocked
        content.hideAppsWhenLocked.isChecked = hideApps
        content.hideAppsWhenLocked.setOnCheckedChangeListener { _, isChecked -> hideApps = isChecked }
        val rows = mutableListOf<AppCompatCheckedTextView>()
        labels.forEachIndexed { index, label ->
            val row = AppCompatCheckedTextView(activity).apply {
                setText(label)
                textSize = 16f
                FontHelper.applyTo(this)
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(context.getColorFromAttr(R.attr.primaryColor))
                minHeight = 52.dpToPx()
                setPaddingRelative(10.dpToPx(), 12.dpToPx(), 10.dpToPx(), 12.dpToPx())
                val background = android.util.TypedValue()
                context.theme.resolveAttribute(android.R.attr.selectableItemBackground, background, true)
                setBackgroundResource(background.resourceId)
                isFocusable = true
                isClickable = true
                setOnClickListener {
                    selected = values[index]
                    rows.forEachIndexed { rowIndex, item ->
                        item.isChecked = rowIndex == index
                        item.checkMarkDrawable = if (item.isChecked) ContextCompat.getDrawable(activity, R.drawable.ic_check) else null
                    }
                }
                isChecked = values[index] == selected
                checkMarkDrawable = if (isChecked) ContextCompat.getDrawable(activity, R.drawable.ic_check) else null
            }
            rows.add(row)
            content.durationOptions.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        content.cancelButton.setOnClickListener { dialog.dismiss() }
        content.protectButton.setOnClickListener {
            dialog.dismiss()
            onConfirm(selected, hideApps)
        }
        return dialog
    }
}
