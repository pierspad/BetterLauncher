package app.olauncher

import android.app.AppOpsManager
import app.olauncher.helper.DeviceSettings

/** Auto-start status must appear only for explicit, readable app-op modes. */
fun runBackgroundAccessRegression() {
    check(DeviceSettings.autostartAllowedFromMode(AppOpsManager.MODE_ALLOWED) == true)
    check(DeviceSettings.autostartAllowedFromMode(AppOpsManager.MODE_IGNORED) == false)
    check(DeviceSettings.autostartAllowedFromMode(AppOpsManager.MODE_ERRORED) == false)
    check(DeviceSettings.autostartAllowedFromMode(AppOpsManager.MODE_DEFAULT) == null)
    check(DeviceSettings.autostartAllowedFromMode(AppOpsManager.MODE_FOREGROUND) == null)
    check(DeviceSettings.autostartAllowedFromMode(null) == null)
    check(DeviceSettings.autostartAllowedFromMode(-1) == null)
}
