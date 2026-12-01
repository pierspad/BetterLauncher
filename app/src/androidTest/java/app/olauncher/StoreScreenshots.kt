package app.olauncher

import android.app.Instrumentation
import android.app.WallpaperManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Process
import android.view.KeyEvent
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.navigation.fragment.NavHostFragment
import app.olauncher.data.Constants
import app.olauncher.data.Folder
import app.olauncher.data.Prefs
import java.io.File

/** Captures the real app UI with disposable demo data; never runs on a physical phone. */
fun captureStoreScreenshots(instrumentation: Instrumentation, language: String) {
    check(Build.HARDWARE in setOf("ranchu", "goldfish")) { "Store screenshots require an emulator" }
    check(language in setOf("en", "it"))
    val context = instrumentation.targetContext
    fun main(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { try { block() } catch (error: Throwable) { failure = error } }
        failure?.let { throw it }
    }
    val prefs = Prefs(context)
    prefs.resetToDefaults()
    context.getSharedPreferences("settings_sections", Context.MODE_PRIVATE).edit().clear().commit()
    val user = Process.myUserHandle()
    val apps = (context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps)
        .getActivityList(null, user).filter { it.applicationInfo.packageName != context.packageName }
    val favoritePackages = listOf("com.android.dialer", "com.android.messaging", "com.android.camera2", "com.android.deskclock", "com.android.calendar", "com.android.settings")
    val favorites = favoritePackages.mapNotNull { pkg -> apps.firstOrNull { it.applicationInfo.packageName == pkg } }
    check(favorites.size >= 4)
    prefs.firstOpen = false
    prefs.firstSettingsOpen = false
    prefs.appLanguageTag = language
    prefs.homeAppsNum = favorites.size
    prefs.homeShortcutIconsNum = 4
    prefs.showHomeIcons = false
    prefs.showDrawerIcons = true
    prefs.autoShowKeyboard = false
    prefs.showStatusBar = true
    prefs.dateTimeVisibility = Constants.DateTime.ON
    prefs.hideSetDefaultLauncher = true
    prefs.textSizeScale = 0.8f
    favorites.forEachIndexed { index, app ->
        prefs.setHomeApp(index + 1, app.label.toString(), app.applicationInfo.packageName, user.toString(), app.componentName.className, false, "")
    }
    prefs.folders = mutableListOf(
        Folder("everyday", if (language == "it") "Ogni giorno" else "Everyday", favorites.take(3).map { "${it.applicationInfo.packageName}|$user" }.toMutableList()),
        Folder("tools", if (language == "it") "Strumenti" else "Tools", favorites.drop(3).map { "${it.applicationInfo.packageName}|$user" }.toMutableList()),
    )
    val wallpaper = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(12, 16, 23)) }
    WallpaperManager.getInstance(context).setBitmap(wallpaper)
    wallpaper.recycle()
    main { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language)) }
    val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
    val output = File(context.cacheDir, "store-screenshots/$language").apply { mkdirs() }
    fun capture(name: String) {
        instrumentation.waitForIdleSync()
        Thread.sleep(1000)
        val time = java.text.SimpleDateFormat("HHmm", java.util.Locale.US).format(java.util.Date())
        instrumentation.uiAutomation.executeShellCommand(
            "am broadcast -a com.android.systemui.demo -e command clock -e hhmm $time"
        ).use { output -> java.io.FileInputStream(output.fileDescriptor).readBytes() }
        Thread.sleep(100)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
    fun host() = activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
    fun fragment() = host().childFragmentManager.primaryNavigationFragment!!
    fun call(name: String) = main { fragment().javaClass.getDeclaredMethod(name).apply { isAccessible = true }.invoke(fragment()) }
    capture("home")
    main { host().navController.navigate(R.id.appListFragment, androidx.core.os.bundleOf(Constants.Key.FLAG to Constants.FLAG_LAUNCH_APP)) }
    capture("drawer-groups")
    main { host().navController.popBackStack(R.id.mainFragment, false); host().navController.navigate(R.id.settingsFragment) }
    capture("settings")
    main {
        val accessibility = fragment().requireView().findViewById<TextView>(R.id.accessibilityShortcut)
        check(accessibility.compoundDrawablesRelative[2] == null) { "Accessibility shortcut must not show a status dot" }
    }
    call("editFontAppearance")
    capture("font-appearance")
    instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
    prefs.wallpaperTwiceDaily = true
    prefs.wallpaperMorningStart = 480
    prefs.wallpaperEveningStart = 1200
    call("showWallpaperOptions")
    capture("wallpaper-rotation")
    instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
    main { host().navController.popBackStack(R.id.mainFragment, false) }
    instrumentation.waitForIdleSync()
    val manager = AppWidgetManager.getInstance(context)
    val provider = manager.installedProviders.firstOrNull { it.provider.packageName == "com.android.deskclock" }
        ?: error("Install the Android clock widget provider")
    val widgetHost = AppWidgetHost(context, Constants.WIDGET_HOST_ID)
    val id = widgetHost.allocateAppWidgetId()
    check(manager.bindAppWidgetIdIfAllowed(id, provider.provider)) { "Grant widget binding to the screenshot emulator first" }
    prefs.widgetId = id
    prefs.widgetEnabled = true
    prefs.widgetProviderPackage = provider.provider.packageName
    prefs.widgetProviderClass = provider.provider.className
    call("renderWidget")
    instrumentation.waitForIdleSync()
    Thread.sleep(800)
    main {
        val container = fragment().requireView().findViewById<android.view.ViewGroup>(R.id.widgetContainer)
        check(container.childCount == 1)
        check(container.getChildAt(0).performLongClick())
    }
    capture("widget-resize")
    instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
    widgetHost.deleteAppWidgetId(id)
    prefs.widgetId = -1
    prefs.widgetEnabled = false
    main { activity.finish() }
}
