package app.olauncher

import android.content.Intent
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.View
import java.util.Locale
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.Gravity
import android.widget.FrameLayout
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.core.view.ViewCompat
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.data.Folder
import app.olauncher.helper.FolderProtectionUi
import app.olauncher.ui.AppDrawerAdapter

/** Draft selection, cancellation, confirmation and recycled folder protection states. */
fun runFolderProtectionUiRegression(instrumentation: android.app.Instrumentation) {
    val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext,
        SettingsLifecycleHostActivity::class.java)
        .putExtra(SettingsLifecycleHostActivity.REGRESSION_EXTRA, true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as SettingsLifecycleHostActivity
    fun main(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { runCatching(block).onFailure { failure = it } }
        failure?.let { throw it }
    }
    var dialog: androidx.appcompat.app.AlertDialog? = null
    try {
        val folder = Folder("test", "Private", unlockMinutes = 5)
        var confirmed: Int? = null
        main {
            dialog = FolderProtectionUi.createDialog(activity, folder) { confirmed = it }.also { it.show() }
            val options = dialog!!.findViewById<android.widget.RadioGroup>(R.id.durationOptions)!!
            check(options.childCount == 4)
            check((0 until options.childCount).all {
                val radio = options.getChildAt(it) as AppCompatRadioButton
                radio.buttonDrawable != null && radio.id != android.view.View.NO_ID
            })
            check((options.getChildAt(1) as AppCompatRadioButton).isChecked)
            options.getChildAt(2).performClick()
            check((options.getChildAt(2) as AppCompatRadioButton).isChecked)
            check(!(options.getChildAt(1) as AppCompatRadioButton).isChecked)
            for (index in 0 until options.childCount) {
                options.getChildAt(index).performClick()
                check((0 until options.childCount).count {
                    (options.getChildAt(it) as AppCompatRadioButton).isChecked
                } == 1) { "Unlock duration must be a single exclusive choice" }
                check(options.checkedRadioButtonId == options.getChildAt(index).id)
            }

            check(folder.unlockMinutes == 5 && confirmed == null)
            dialog!!.findViewById<android.view.View>(R.id.cancelButton)!!.performClick()
            check(confirmed == null)
            dialog = FolderProtectionUi.createDialog(activity, folder) { minutes ->
                confirmed = minutes
            }.also { it.show() }
        }
        instrumentation.waitForIdleSync()
        main {
            val root = dialog!!.window!!.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            java.io.File(activity.cacheDir, "folder-protection-dialog.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
            val options = dialog!!.findViewById<android.widget.RadioGroup>(R.id.durationOptions)!!
            options.getChildAt(3).performClick()
            dialog!!.findViewById<android.view.View>(R.id.protectButton)!!.performClick()
            check(confirmed == 0 && !folder.locked && folder.unlockMinutes == 5)

            var toggledHide: Boolean? = null
            val manageToggle = FolderProtectionUi.createHideAppsSwitch(activity, checked = true) { toggledHide = it }
            check(manageToggle.isChecked)
            manageToggle.performClick()
            check(!manageToggle.isChecked && toggledHide == false)

            val languages = listOf("en", "ar", "bn", "ca", "de", "es-ES", "es-US", "fr", "he", "hi", "hr", "hu",
                "id", "it", "ja", "ko", "nl", "pl", "pt-BR", "ru", "sv", "tr", "uk", "zh")
            val durationLabels = listOf(R.string.folder_one_minute, R.string.folder_five_minutes,
                R.string.folder_fifteen_minutes, R.string.folder_until_screen_off)
            for (language in languages) for (scale in listOf(1f, 2f)) {
                val config = Configuration(activity.resources.configuration).apply {
                    setLocale(Locale.forLanguageTag(language))
                    fontScale = scale
                }
                val localized = ContextThemeWrapper(activity.createConfigurationContext(config), R.style.AppTheme)
                val variant = FolderProtectionUi.createDialog(localized, folder) {}.apply { create() }
                try {
                    val root = variant.window!!.decorView
                    root.layoutDirection = config.layoutDirection
                    val width = (320 * localized.resources.displayMetrics.density).toInt()
                    val height = (640 * localized.resources.displayMetrics.density).toInt()
                    root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                    root.layout(0, 0, width, height)
                    val options = variant.findViewById<android.widget.RadioGroup>(R.id.durationOptions)!!
                    for (index in durationLabels.indices) {
                        val radio = options.getChildAt(index) as AppCompatRadioButton
                        check(radio.text == localized.getString(durationLabels[index]))
                        check(radio.compoundPaddingStart > radio.paddingStart) {
                            "Radio indicator must precede the label, including RTL: $language"
                        }
                        val layout = checkNotNull(radio.layout)
                        check((0 until layout.lineCount).none { layout.getEllipsisCount(it) > 0 })
                        check(layout.height <= radio.height - radio.compoundPaddingTop - radio.compoundPaddingBottom) {
                            "Clipped duration: $language at $scale"
                        }
                    }
                    if (language in listOf("it", "ar", "de") && scale == 1f) {
                        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        root.draw(Canvas(image))
                        java.io.File(activity.cacheDir, "group-duration-$language.png").outputStream().use {
                            image.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        image.recycle()
                    }
                } finally { variant.dismiss() }
            }

            val adapter = AppDrawerAdapter(Constants.FLAG_LAUNCH_APP, Gravity.START,
                appClickListener = {}, appInfoListener = {}, appDeleteListener = {},
                appHideListener = { _, _ -> }, appRenameListener = { _, _ -> })
            val holder = adapter.onCreateViewHolder(FrameLayout(activity), AppDrawerAdapter.VIEW_TYPE_FOLDER_HEADER)
                as AppDrawerAdapter.FolderHeaderViewHolder
            fun bind(protected: Boolean, unlocked: Boolean) {
                holder.bind(AppModel.FolderHeader("test", "Private", protected, unlocked),
                    Gravity.START, {}, {}, null, null, null)
            }
            bind(true, false)
            check(ViewCompat.getStateDescription(holder.itemView) == activity.getString(R.string.folder_state_locked))
            bind(true, true)
            check(ViewCompat.getStateDescription(holder.itemView) == activity.getString(R.string.folder_state_unlocked))
            bind(false, false)
            check(ViewCompat.getStateDescription(holder.itemView) == null)
            check(setOf(FolderProtectionUi.icon(false, false), FolderProtectionUi.icon(true, false),
                FolderProtectionUi.icon(true, true)).size == 3)
        }
    } finally {
        main { dialog?.dismiss(); activity.finish() }
        instrumentation.waitForIdleSync()
    }
}
