package app.olauncher.helper

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment

/** User-picked APK -> Android source permission, if needed -> system installer. */
internal class IconPackInstaller(private val fragment: Fragment,
                                 private val onFinished: () -> Unit,
                                 private val onError: () -> Unit) {
    private var pending: Uri? = null
    private val installer = fragment.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        finish()
    }
    private val sourcePermission = fragment.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (allowed()) launchInstaller() else finish()
    }
    private val picker = fragment.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) { finish(); return@registerForActivityResult }
        pending = uri
        runCatching {
            fragment.requireContext().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            if (allowed()) launchInstaller() else sourcePermission.launch(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.fromParts("package", fragment.requireContext().packageName, null)))
        } catch (_: RuntimeException) { onError(); finish() }
    }

    private fun allowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
        fragment.requireContext().packageManager.canRequestPackageInstalls()

    fun chooseApk() {
        try { picker.launch(arrayOf(APK_MIME)) }
        catch (_: RuntimeException) { onError(); finish() }
    }

    private fun launchInstaller() {
        val uri = pending ?: return
        try { installer.launch(installIntent(uri)) }
        catch (_: RuntimeException) { onError(); finish() }
    }

    private fun finish() {
        pending?.let { uri -> runCatching {
            fragment.requireContext().contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } }
        pending = null
        onFinished()
    }

    fun save(state: Bundle) { state.putString(STATE_KEY, pending?.toString()) }
    fun restore(state: Bundle?) { pending = state?.getString(STATE_KEY)?.let(Uri::parse) }

    companion object {
        private const val STATE_KEY = "pendingIconPackApk"
        const val APK_MIME = "application/vnd.android.package-archive"
        internal fun installIntent(uri: Uri): Intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            clipData = ClipData.newRawUri("APK", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
