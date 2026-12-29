package app.olauncher

import android.content.Context
import android.content.ContextWrapper
import android.os.Process
import app.olauncher.data.Folder
import app.olauncher.data.Prefs
import app.olauncher.data.IconSlotData
import org.json.JSONObject
import java.io.File

/** Complete portable-state round trip, with the explicit device-state exclusions. */
fun runBackupCoverageRegression(base: Context) {
    val context = object : ContextWrapper(base) {
        override fun getSharedPreferences(name: String, mode: Int) =
            base.getSharedPreferences("backup-coverage-$name", mode)
        override fun getFilesDir(): File = base.getDir("backup-coverage-fonts", Context.MODE_PRIVATE)
    }
    val raw = context.getSharedPreferences("com.pierspad.betterlauncher", Context.MODE_PRIVATE)
    val sections = context.getSharedPreferences("settings_sections", Context.MODE_PRIVATE)
    fun entry(type: String, value: Any) = JSONObject().put("t", type).put("v", value)
    try {
        raw.edit().clear().commit()
        sections.edit().clear().commit()
        context.filesDir.listFiles()?.forEach { it.delete() }
        val prefs = Prefs(context)
        check(prefs.textSizeScale == 0.8f && prefs.surfaceTextSizeScale(true) == 0.8f)
        raw.edit().putFloat("TEXT_SIZE_SCALE", 1.2f).commit()
        check(Prefs(context).textSizeScale == 1.2f) { "An existing text size was overwritten" }
        raw.edit().remove("TEXT_SIZE_SCALE").commit()
        val defaults = prefs.exportToJson()
        check(JSONObject(defaults).getJSONObject("TEXT_SIZE_SCALE").getDouble("v").toFloat() == 0.8f)
        prefs.textSizeScale = 1.5f
        check(prefs.importFromJson(defaults) && prefs.textSizeScale == 0.8f)
        check(prefs.importFromJson("{}") && prefs.textSizeScale == 1f) { "Legacy omitted text scale must keep the old 100% default" }
        prefs.resetToDefaults()
        prefs.textSizeScale = 1.1f
        prefs.homeFontFamily = "serif"
        prefs.drawerFontFamily = "monospace"
        prefs.fontsLinked = false
        prefs.homeTextSizeScale = 0.7f
        prefs.drawerTextSizeScale = 1.3f
        prefs.showHomeOnlyIcons = true
        prefs.iconPackPackage = "demo.icons"
        prefs.homeContrastProtection = false
        prefs.drawerGroupOrderLocked = true
        prefs.searchMode = 2
        prefs.wallpaperTwiceDaily = true
        prefs.wallpaperMorningStart = 480
        prefs.wallpaperEveningStart = 1200
        prefs.wallpaperFitImage = true
        prefs.dailyWallpaper = true
        prefs.dailyWallpaperFolder = "content://demo/day"
        prefs.wallpaperEveningFolder = "content://demo/night"
        prefs.widgetEnabled = true
        prefs.widgetId = 41
        prefs.widgetSize = "41:300:-1"
        prefs.widgetProviderPackage = "demo.widget"
        prefs.widgetProviderClass = "demo.widget.Provider"
        prefs.lockModeOn = true
        prefs.xiaomiGestures = true
        prefs.hiddenApps = mutableSetOf("demo.hidden|0")
        prefs.lockedApps = mutableSetOf("demo.locked|0")
        prefs.limitedApps = mutableSetOf("demo.limited|0")
        prefs.setLimitLevel("demo.limited|0", 3)
        prefs.setLimitUntil("demo.limited|0", 123456L)
        prefs.incrementUsage("demo.app|0")
        prefs.folders = mutableListOf(Folder("reading", "Reading", mutableListOf("demo.app|0")))
        for (slot in 1..8) prefs.setHomeApp(slot, "App $slot", "demo.app$slot", Process.myUserHandle().toString(), "demo.app$slot.Main", slot == 8, if (slot == 8) "shortcut" else "")
        prefs.setFolderAt(2, true, "reading")
        for (slot in 0..7) prefs.writeIconSlot(slot, IconSlotData(slot, 7 - slot, "demo.icon$slot", "demo.icon$slot.Main", "0", "Action $slot"))
        prefs.setAppRenameLabel("shortcut-with-arbitrary-id", "Custom name")
        sections.edit().putBoolean("settings:general", true).putBoolean("settings:gestures", false).commit()
        val font = File(context.filesDir, "custom_font")
        font.writeBytes(File("/system/fonts").listFiles()!!.first { it.extension == "ttf" && it.length() in 1..(1024 * 1024) }.readBytes())
        prefs.fontFamily = "custom:demo"
        prefs.customFontPath = font.absolutePath
        val source = JSONObject(prefs.exportToJson())
        check(source.has("CUSTOM_FONT_BASE64") && source.has("SETTINGS_SECTIONS"))
        check(prefs.importFromJson(source.toString()))
        val restored = JSONObject(prefs.exportToJson())
        val deviceSpecific = setOf("BACKUP_FORMAT_VERSION", "LOCK_MODE", "XIAOMI_GESTURES", "DAILY_WALLPAPER", "DAILY_WALLPAPER_FOLDER", "WALLPAPER_EVENING_FOLDER", "WIDGET_ID", "WIDGET_SIZE")
        for (key in source.keys()) {
            if (key !in deviceSpecific) check(source.getJSONObject(key).toString() == restored.getJSONObject(key).toString()) { "Backup round trip lost $key" }
        }
        check(!prefs.lockModeOn && !prefs.xiaomiGestures && !prefs.dailyWallpaper)
        check(prefs.dailyWallpaperFolder.isEmpty() && prefs.wallpaperEveningFolder.isEmpty())
        check(prefs.widgetId == -1 && prefs.widgetSize == "-1:300:-1")
        prefs.adoptRestoredWidgetSize(55)
        check(prefs.widgetSize == "55:300:-1")
        check(prefs.searchMode == 2 && prefs.folders.single().apps.single() == "demo.app|0")
        check(sections.getBoolean("settings:general", false))
        check(font.isFile && prefs.customFontPath == font.absolutePath)
        val withoutFont = JSONObject(source.toString()).apply {
            remove("CUSTOM_FONT_BASE64")
            put("HOME_FONT_FAMILY", entry("s", "custom:demo"))
            put("DRAWER_FONT_FAMILY", entry("s", "custom:demo"))
        }
        check(prefs.importFromJson(withoutFont.toString()))
        check(prefs.fontFamily.isEmpty() && prefs.homeFontFamily.isEmpty() && prefs.drawerFontFamily.isEmpty() && !font.exists())
        val before = JSONObject(prefs.exportToJson()).apply { remove("BACKUP_FORMAT_VERSION") }.toString()
        for ((key, value) in listOf("FOLDERS" to "invalid", "WIDGET_SIZE" to "41:broken:-1", "SETTINGS_SECTIONS" to "{\"settings:general\":\"yes\"}")) {
            val invalid = JSONObject(prefs.exportToJson()).put(key, entry("s", value))
            check(!prefs.importFromJson(invalid.toString())) { "Accepted invalid $key" }
            check(JSONObject(prefs.exportToJson()).apply { remove("BACKUP_FORMAT_VERSION") }.toString() == before) { "Invalid $key changed settings" }
        }
    } finally {
        raw.edit().clear().commit()
        sections.edit().clear().commit()
        context.filesDir.listFiles()?.forEach { it.delete() }
    }
}
