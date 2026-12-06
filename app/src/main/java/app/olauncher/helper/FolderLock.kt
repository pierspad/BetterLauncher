package app.olauncher.helper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.olauncher.R
import app.olauncher.data.Folder

/** Authorizations are process-local and always expire when the screen turns off. */
object FolderLock {
    private val unlockedUntil = mutableMapOf<String, Long>()
    private var observingScreen = false

    fun isUnlocked(folder: Folder): Boolean =
        (unlockedUntil[folder.id] ?: 0L) > SystemClock.elapsedRealtime()

    fun relock(id: String) { unlockedUntil.remove(id) }

    fun authenticate(activity: FragmentActivity, folder: Folder, onSuccess: () -> Unit) {
        if (!observingScreen) {
            ContextCompat.registerReceiver(activity.applicationContext, object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    unlockedUntil.clear()
                }
            }, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
            observingScreen = true
        }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    unlockedUntil[folder.id] = if (folder.unlockMinutes <= 0) Long.MAX_VALUE
                        else SystemClock.elapsedRealtime() + folder.unlockMinutes * 60_000L
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    activity.showToast(errString.toString())
                }
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(if (folder.locked) R.string.folder_unlock else R.string.folder_lock))
            .setSubtitle(folder.name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            info.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION")
            info.setDeviceCredentialAllowed(true)
        }
        try {
            prompt.authenticate(info.build())
        } catch (_: Exception) {
            activity.showToast(activity.getString(R.string.set_up_screen_lock_for_app_lock))
        }
    }
}
