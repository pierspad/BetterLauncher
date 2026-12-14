package app.olauncher

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.Gravity
import android.widget.FrameLayout
import androidx.appcompat.widget.AppCompatCheckedTextView
import androidx.appcompat.widget.SwitchCompat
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
        var confirmedHide: Boolean? = null
        main {
            dialog = FolderProtectionUi.createDialog(activity, folder) { confirmed = it }.also { it.show() }
            val options = dialog!!.findViewById<android.widget.LinearLayout>(R.id.durationOptions)!!
            val hideSwitch = dialog!!.findViewById<SwitchCompat>(R.id.hideAppsWhenLocked)!!
            check(hideSwitch.isChecked) { "Default folder protection must start with hideAppsWhenLocked enabled" }
            hideSwitch.performClick()
            check(!hideSwitch.isChecked)
            check((options.getChildAt(1) as AppCompatCheckedTextView).isChecked)
            options.getChildAt(2).performClick()
            check((options.getChildAt(2) as AppCompatCheckedTextView).isChecked)
            check(!(options.getChildAt(1) as AppCompatCheckedTextView).isChecked)
            check(folder.unlockMinutes == 5 && folder.hideAppsWhenLocked && confirmed == null)
            dialog!!.findViewById<android.view.View>(R.id.cancelButton)!!.performClick()
            check(confirmed == null && folder.hideAppsWhenLocked)
            dialog = FolderProtectionUi.createDialog(activity, folder) { minutes, hideApps ->
                confirmed = minutes
                confirmedHide = hideApps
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
            val options = dialog!!.findViewById<android.widget.LinearLayout>(R.id.durationOptions)!!
            val hideSwitch = dialog!!.findViewById<SwitchCompat>(R.id.hideAppsWhenLocked)!!
            check(hideSwitch.isChecked)
            hideSwitch.performClick()
            options.getChildAt(3).performClick()
            dialog!!.findViewById<android.view.View>(R.id.protectButton)!!.performClick()
            check(confirmed == 0 && confirmedHide == false && !folder.locked && folder.unlockMinutes == 5 && folder.hideAppsWhenLocked)

            var toggledHide: Boolean? = null
            val manageToggle = FolderProtectionUi.createHideAppsSwitch(activity, checked = true) { toggledHide = it }
            check(manageToggle.isChecked)
            manageToggle.performClick()
            check(!manageToggle.isChecked && toggledHide == false)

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
