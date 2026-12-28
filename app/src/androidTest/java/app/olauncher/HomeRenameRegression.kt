package app.olauncher

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.navigation.fragment.NavHostFragment
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.ui.AppDrawerAdapter
import app.olauncher.ui.AppDrawerFragment

fun runHomeRenameLabelRegression(context: Context) {
    val prefs = Prefs(context)
    prefs.resetToDefaults()
    prefs.setHomeApp(1, "Morphe", "app.morphe", "UserHandle{0}", "Main", false, "")
    prefs.setHomeApp(2, "Morphe", "app.morphe", "UserHandle{10}", "Other", false, "")
    prefs.setHomeApp(3, "Compose", "app.morphe", "UserHandle{0}", "", true, "compose")
    prefs.setHomeApp(4, "Work compose", "app.morphe", "UserHandle{10}", "", true, "compose")
    prefs.setHomeApp(5, "Other compose", "app.other", "UserHandle{0}", "", true, "compose")
    val identities = (1..5).map(prefs::readHomeSlot)
    prefs.setAppRenameLabel("app.morphe", "Morphe Pepe")
    check(prefs.getHomeAppDisplayName(1) == "Morphe Pepe")
    check(prefs.getHomeAppDisplayName(2) == "Morphe Pepe") // App aliases are package-wide in the drawer.
    check(prefs.getHomeAppDisplayName(3) == "Compose")
    prefs.setShortcutRenameLabel("app.morphe", "UserHandle{0}", "compose", "Pepe compose")
    check(prefs.getHomeAppDisplayName(3) == "Pepe compose")
    check(prefs.getHomeAppDisplayName(4) == "Work compose")
    check(prefs.getHomeAppDisplayName(5) == "Other compose")
    prefs.setAppRenameLabel("app.morphe", "Morphe")
    check(prefs.getHomeAppDisplayName(1) == "Morphe")
    prefs.setAppRenameLabel("app.morphe", "")
    check(prefs.getHomeAppDisplayName(1) == "Morphe")
    check((1..5).map(prefs::readHomeSlot) == identities) { "Renaming changed a home launch target" }
    prefs.resetToDefaults()
}

/** Real drawer rename callback -> return Home -> persisted Home rendering. */
fun runHomeRenameUiRegression(instrumentation: Instrumentation) {
    val context = instrumentation.targetContext
    val prefs = Prefs(context)
    val raw = context.getSharedPreferences("com.pierspad.betterlauncher", Context.MODE_PRIVATE)
    val previous = raw.all
    val user = Process.myUserHandle()
    val target = (context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps)
        .getActivityList(null, user).first { it.applicationInfo.packageName != context.packageName }
    val app = AppModel.App(target.label.toString(), null, target.applicationInfo.packageName,
        target.componentName.className, user = user)
    fun main(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { try { block() } catch (error: Throwable) { failure = error } }
        failure?.let { throw it }
    }
    var activity: MainActivity? = null
    try {
        main {
            prefs.firstOpen = false
            prefs.homeAppsNum = 2
            prefs.showHomeOnlyIcons = false
            prefs.setAppRenameLabel(app.appPackage, app.appLabel)
            for (slot in 1..2) {
                prefs.setHomeApp(slot, app.appLabel, app.appPackage, user.toString(), app.activityClassName, false, "")
                prefs.setFolderAt(slot, false, "")
            }
        }
        activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        instrumentation.waitForIdleSync()
        val host = activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        fun assertLabels(expected: String) = main {
            val home = host.childFragmentManager.primaryNavigationFragment!!
            for (id in listOf(R.id.homeApp1, R.id.homeApp2)) {
                val actual = home.requireView().findViewById<TextView>(id).text.toString()
                check(actual == expected) { "Home label '$actual' did not update to '$expected'" }
            }
        }
        assertLabels(app.appLabel)
        for (label in listOf("Morphe Pepe", app.appLabel)) {
            main {
                host.navController.navigate(R.id.action_mainFragment_to_appListFragment,
                    bundleOf(Constants.Key.FLAG to Constants.FLAG_LAUNCH_APP))
            }
            instrumentation.waitForIdleSync()
            main {
                val drawer = host.childFragmentManager.primaryNavigationFragment as AppDrawerFragment
                val adapter = AppDrawerFragment::class.java.getDeclaredField("adapter")
                    .apply { isAccessible = true }.get(drawer) as AppDrawerAdapter
                @Suppress("UNCHECKED_CAST")
                val rename = AppDrawerAdapter::class.java.getDeclaredField("appRenameListener")
                    .apply { isAccessible = true }.get(adapter) as (AppModel, String) -> Unit
                rename(app, label)
                check(host.navController.popBackStack())
            }
            instrumentation.waitForIdleSync()
            assertLabels(label)
            check(prefs.getAppPackage(1) == app.appPackage && prefs.getAppActivityClassName(1) == app.activityClassName)
            check(Prefs(context).getHomeAppDisplayName(1) == label)
        }
        main {
            host.navController.navigate(R.id.action_mainFragment_to_appListFragment,
                bundleOf(Constants.Key.FLAG to Constants.FLAG_LAUNCH_APP))
        }
        instrumentation.waitForIdleSync()
        main {
            val drawer = host.childFragmentManager.primaryNavigationFragment as AppDrawerFragment
            val exit = AppDrawerFragment::class.java.getDeclaredMethod("checkMessageAndExit")
                .apply { isAccessible = true }
            exit.invoke(drawer)
            check(host.navController.currentDestination?.id == R.id.mainFragment)
            exit.invoke(drawer) // A late overscroll callback must not pop Home as well.
            check(host.navController.currentDestination?.id == R.id.mainFragment)
        }
    } finally {
        main {
            activity?.finish()
            val editor = raw.edit().clear()
            for ((key, value) in previous) when (value) {
                is String -> editor.putString(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
            check(editor.commit())
        }
    }
}
