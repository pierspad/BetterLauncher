package app.olauncher.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Base64
import android.view.Gravity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import app.olauncher.BuildConfig
import app.olauncher.helper.WallpaperPeriod
import java.io.File
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import org.json.JSONArray
import org.json.JSONObject

internal const val DEFAULT_TEXT_SIZE_SCALE = 0.8f

/**
 * Typed facade over the app's single [SharedPreferences] file.
 *
 * Every scalar setting is a one-line delegated property (see the factories at the
 * bottom of the class); per-slot data (the 8 home apps, the shortcut-icon column,
 * folders, the soft-limit state) is exposed through small indexed accessors whose
 * keys are built as "PREFIX_$index" — identical to the historical keys, so existing
 * installs and backups keep working unchanged.
 */
class Prefs(private val context: Context) {

    private val preferenceTypes = mutableMapOf<String, String>()
    private val preferenceReaders = mutableMapOf<String, () -> Any?>()

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_FILENAME, Context.MODE_PRIVATE)

    private companion object {
        const val PREFS_FILENAME = "com.pierspad.betterlauncher"
        const val HOME_SLOTS = 8
        val importLock = Any()

        // Keys that need special handling during import (see importFromJson).
        const val LOCK_MODE = "LOCK_MODE"
        const val SCREEN_TIME_APP_PACKAGE = "SCREEN_TIME_APP_PACKAGE"
        const val SCREEN_TIME_APP_USER = "SCREEN_TIME_APP_USER"
        const val SCREEN_TIME_APP_CLASS_NAME = "SCREEN_TIME_APP_CLASS_NAME"
        const val CUSTOM_FONT_EXPORT_KEY = "CUSTOM_FONT_BASE64"
        const val CUSTOM_FONT_FILENAME = "custom_font"
    }

    // ---- First-run flags ----
    var firstOpen by bool("FIRST_OPEN", true)
    var firstOpenTime by long("FIRST_OPEN_TIME")
    var firstSettingsOpen by bool("FIRST_SETTINGS_OPEN", true)
    var firstHide by bool("FIRST_HIDE", true)

    // ---- General behaviour ----
    var lockModeOn by bool(LOCK_MODE)
    var autoShowKeyboard by bool("AUTO_SHOW_KEYBOARD", true)
    var keyboardMessageShown by bool("KEYBOARD_MESSAGE")
    var showStatusBar by bool("STATUS_BAR")
    var swipeLeftEnabled by bool("SWIPE_LEFT_ENABLED", true)
    var swipeRightEnabled by bool("SWIPE_RIGHT_ENABLED", true)
    var swipeDownAction by int("SWIPE_DOWN_ACTION", Constants.SwipeDownAction.NOTIFICATIONS)
    var hideSetDefaultLauncher by bool("HIDE_SET_DEFAULT_LAUNCHER")
    var toShowHintCounter by int("SHOW_HINT_COUNTER", 1)
    var aboutClicked by bool("ABOUT_CLICKED")
    var rateClicked by bool("RATE_CLICKED")
    var screenTimeLastUpdated by long("SCREEN_TIME_LAST_UPDATED")
    var launcherRestartTimestamp by long("LAUNCHER_RECREATE_TIMESTAMP")

    // Set right before a settings-initiated recreate (theme/font/text size) so the
    // launcher reopens the Settings screen instead of dropping back to the home.
    var reopenSettingsAfterRestart by bool("REOPEN_SETTINGS")
    var settingsScrollY by int("SETTINGS_SCROLL_Y")

    // ---- Look & feel ----
    // Keep the legacy key registered so older backups can still be imported.
    private val legacyAppTheme by int("APP_THEME", AppCompatDelegate.MODE_NIGHT_YES)
    var dailyWallpaper by bool("DAILY_WALLPAPER")
    var dailyWallpaperLastDay by string("DAILY_WALLPAPER_LAST_DAY")
    var dailyWallpaperFolder by string("DAILY_WALLPAPER_FOLDER")
    var dailyWallpaperLastPhoto by string("DAILY_WALLPAPER_LAST_PHOTO")
    var wallpaperFitImage by bool("WALLPAPER_FIT_IMAGE")
    var wallpaperScheduleToken by string("WALLPAPER_SCHEDULE_TOKEN")
    var wallpaperTwiceDaily by bool("WALLPAPER_TWICE_DAILY")
    var wallpaperMorningStart by int("WALLPAPER_MORNING_START", WallpaperPeriod.DEFAULT_MORNING_START)
    var wallpaperEveningStart by int("WALLPAPER_EVENING_START", WallpaperPeriod.DEFAULT_EVENING_START)
    var wallpaperEveningFolder by string("WALLPAPER_EVENING_FOLDER")
    var wallpaperEveningLastPhoto by string("WALLPAPER_EVENING_LAST_PHOTO")
    var textSizeScale by float("TEXT_SIZE_SCALE", DEFAULT_TEXT_SIZE_SCALE)
    var clockMinutes by bool("CLOCK_MINUTES", true)
    var clockSizeOption by int("CLOCK_SIZE_OPTION", 1)
    var dateSizeOption by int("DATE_SIZE_OPTION", 1)
    var clockArrangement by int("CLOCK_ARRANGEMENT", 0)
    var clockSeconds by bool("CLOCK_SECONDS")
    var dateTimeVisibility by int("DATE_TIME_VISIBILITY", Constants.DateTime.ON)

    // Selected font. Empty string = system default. A value starting with "custom:"
    // means a user-imported font file whose absolute path is in [customFontPath];
    // any other value is a built-in Android font family name (e.g. "serif").
    var fontFamily by string("FONT_FAMILY")
    var customFontPath by string("CUSTOM_FONT_PATH")
    // Sentinel/zero preserve the previous global typography until explicitly customized.
    var homeFontFamily by string("HOME_FONT_FAMILY", "__inherit__")
    var drawerFontFamily by string("DRAWER_FONT_FAMILY", "__inherit__")
    var fontsLinked by bool("FONTS_LINKED", true)
    var homeTextSizeScale by float("HOME_TEXT_SIZE_SCALE", 0f)
    var drawerTextSizeScale by float("DRAWER_TEXT_SIZE_SCALE", 0f)

    fun surfaceFontFamily(home: Boolean): String =
        (if (home || fontsLinked) homeFontFamily else drawerFontFamily)
            .let { if (it == "__inherit__") fontFamily else it }

    fun surfaceTextSizeScale(home: Boolean): Float =
        (if (home || fontsLinked) homeTextSizeScale else drawerTextSizeScale)
            .let { if (it == 0f) textSizeScale else it.coerceIn(0.5f, 1.5f) }

    var showHomeIcons by bool("SHOW_HOME_ICONS")
    var showDrawerIcons by bool("SHOW_DRAWER_ICONS")
    var drawerGroupsCollapsed by bool("DRAWER_GROUPS_COLLAPSED")
    // Legacy key retained for backup compatibility. Its value seeds the narrower
    // in-group ordering lock once for users who had enabled the former setting.
    var homeLayoutLocked by bool("HOME_LAYOUT_LOCKED")
    var drawerGroupOrderLocked by bool("DRAWER_GROUP_ORDER_LOCKED", homeLayoutLocked)
    var showHomeOnlyIcons by bool("SHOW_HOME_ONLY_ICONS")
    var useColorfulIcons by bool("USE_COLORFUL_ICONS")
    var iconPackPackage by string("ICON_PACK_PACKAGE")

    // Scrim intensity (0f..1f) for the home screen and the app drawer respectively.
    // A value of 0 means no scrim.
    var homeContrastProtection by bool("HOME_CONTRAST_PROTECTION", true)
    var opacityHome by float("OPACITY_HOME", 0.05f)
    var opacityDrawer by float("OPACITY_DRAWER", 0.4f)

    // ---- Alignment ----
    var homeAlignment by int("HOME_ALIGNMENT", Gravity.START)
    var homeBottomAlignment by bool("HOME_BOTTOM_ALIGNMENT")
    var clockAlignment by int("CLOCK_ALIGNMENT", Gravity.START)
    var shortcutIconsAlignment by int("SHORTCUT_ICONS_ALIGNMENT", Gravity.END)
    var screenTimeAlignment by int("SCREEN_TIME_ALIGNMENT", Gravity.END)
    var homeVerticalAlignment by int("HOME_VERTICAL_ALIGNMENT", Gravity.BOTTOM)
    var appLabelAlignment by int("APP_LABEL_ALIGNMENT", Gravity.START)

    // ---- Home screen ----
    var homeAppsNum by int("HOME_APPS_NUM", 6)

    // Number of home-screen shortcut icons (right column) shown, 0..SHORTCUT_COUNT.
    // 0 means the icons column is hidden entirely.
    var homeShortcutIconsNum by int("HOME_SHORTCUT_ICONS_NUM", 6)

    // The feature has no dedicated on/off switch: it is simply "on" whenever the user
    // keeps at least one icon slot (slider 0..N).
    val shortcutIconsEnabled: Boolean get() = homeShortcutIconsNum > 0

    // ---- Hidden / locked / limited apps (keys are "package|user") ----
    var hiddenApps by stringSet("HIDDEN_APPS")
    var hiddenAppsUpdated by bool("HIDDEN_APPS_UPDATED")

    // Apps protected behind biometric / device-credential.
    var lockedApps by stringSet("LOCKED_APPS")

    fun isAppLocked(key: String): Boolean = prefs.getStringSet("LOCKED_APPS", null)?.contains(key) == true

    // ---- Soft app limit ("use it less"): progressive cooldown, no password ----
    var limitedApps by stringSet("LIMITED_APPS")

    fun isAppLimited(key: String): Boolean = prefs.getStringSet("LIMITED_APPS", null)?.contains(key) == true

    // Master switch. When off, limited apps open freely (selection is preserved).
    var appLimitEnabled by bool("APP_LIMIT_ENABLED", true)

    var lastOpenedLimitedApp by string("LAST_OPENED_LIMITED_APP")
    var lastDecayDay by long("LAST_DECAY_DAY")

    // Per-app cooldown state, stored under per-key suffixes to avoid a serialized blob.
    fun limitLevel(key: String): Int = prefs.getInt("LIMIT_LEVEL_$key", 0)
    fun setLimitLevel(key: String, value: Int) = prefs.edit { putInt("LIMIT_LEVEL_$key", value) }

    fun limitUntil(key: String): Long = prefs.getLong("LIMIT_UNTIL_$key", 0L)
    fun setLimitUntil(key: String, value: Long) = prefs.edit { putLong("LIMIT_UNTIL_$key", value) }

    fun limitRetryCount(key: String): Int = prefs.getInt("LIMIT_RETRY_COUNT_$key", 0)
    fun setLimitRetryCount(key: String, value: Int) = prefs.edit { putInt("LIMIT_RETRY_COUNT_$key", value) }

    fun limitLastOpenDay(key: String): Long = prefs.getLong("LIMIT_LAST_OPEN_DAY_$key", 0L)
    fun setLimitLastOpenDay(key: String, value: Long) = prefs.edit { putLong("LIMIT_LAST_OPEN_DAY_$key", value) }

    fun setDecayedLimit(key: String, level: Int, day: Long) = prefs.edit {
        putInt("LIMIT_LEVEL_$key", level)
        putLong("LIMIT_LAST_OPEN_DAY_$key", day)
    }

    fun finishLimitedSession(key: String, until: Long?) = prefs.edit {
        if (until != null) {
            putLong("LIMIT_UNTIL_$key", until)
            putInt("LIMIT_RETRY_COUNT_$key", 0)
        }
        putString("LAST_OPENED_LIMITED_APP", "")
    }

    fun clearLimitState(key: String) = prefs.edit {
        remove("LIMIT_LAST_OPEN_$key")
        remove("LIMIT_LEVEL_$key")
        remove("LIMIT_UNTIL_$key")
        remove("LIMIT_RETRY_COUNT_$key")
        remove("LIMIT_LAST_OPEN_DAY_$key")
    }

    var appLanguageTag by string("APP_LANGUAGE_TAG")

    // ---- Drawer search ----
    var searchSettingsEnabled by bool("SEARCH_SETTINGS_ENABLED", true)
    var searchContactsEnabled by bool("SEARCH_CONTACTS_ENABLED")
    private var storedSearchMode by int("SEARCH_MODE", 0)
    private var preciseSearchDefaultApplied by bool("PRECISE_SEARCH_DEFAULT_APPLIED")

    var searchMode: Int
        get() {
            if (!preciseSearchDefaultApplied) synchronized(importLock) {
                if (!preciseSearchDefaultApplied) prefs.edit {
                    putInt("SEARCH_MODE", 0)
                    putBoolean("PRECISE_SEARCH_DEFAULT_APPLIED", true)
                }
            }
            return storedSearchMode
        }
        set(value) {
            require(value == 0 || value == 2)
            prefs.edit {
                putInt("SEARCH_MODE", value)
                putBoolean("PRECISE_SEARCH_DEFAULT_APPLIED", true)
            }
        }

    // Per-app launch counter used to rank search results by frequency of use.
    fun getUsageCount(key: String): Int = prefs.getInt("USAGE_$key", 0)
    fun incrementUsage(key: String) = prefs.edit { putInt("USAGE_$key", getUsageCount(key) + 1) }

    // ---- App drawer cache ----
    // A JSON snapshot of the last computed regular-app list, used to show the drawer
    // instantly on cold start while a fresh list is loaded from PackageManager.
    var appListCache by string("APP_LIST_CACHE")

    // ---- Swipe apps ----
    var appNameSwipeLeft by string("APP_NAME_SWIPE_LEFT", "Camera")
    var appNameSwipeRight by string("APP_NAME_SWIPE_RIGHT", "Phone")
    var appPackageSwipeLeft by string("APP_PACKAGE_SWIPE_LEFT")
    var appPackageSwipeRight by string("APP_PACKAGE_SWIPE_RIGHT")
    var appActivityClassNameSwipeLeft by nullableString("APP_ACTIVITY_CLASS_NAME_SWIPE_LEFT")
    var appActivityClassNameRight by nullableString("APP_ACTIVITY_CLASS_NAME_SWIPE_RIGHT")
    var appUserSwipeLeft by string("APP_USER_SWIPE_LEFT")
    var appUserSwipeRight by string("APP_USER_SWIPE_RIGHT")
    var shortcutIdSwipeLeft by string("SHORTCUT_ID_SWIPE_LEFT")
    var isShortcutSwipeLeft by bool("IS_SHORTCUT_SWIPE_LEFT")
    var shortcutIdSwipeRight by string("SHORTCUT_ID_SWIPE_RIGHT")
    var isShortcutSwipeRight by bool("IS_SHORTCUT_SWIPE_RIGHT")

    // ---- Clock / calendar / screen-time target apps ----
    var clockAppPackage by string("CLOCK_APP_PACKAGE")
    var clockAppUser by string("CLOCK_APP_USER")
    var clockAppClassName by nullableString("CLOCK_APP_CLASS_NAME")
    var calendarAppPackage by string("CALENDAR_APP_PACKAGE")
    var calendarAppUser by string("CALENDAR_APP_USER")
    var calendarAppClassName by nullableString("CALENDAR_APP_CLASS_NAME")
    var screenTimeAppPackage by string(SCREEN_TIME_APP_PACKAGE)
    var screenTimeAppUser by string(SCREEN_TIME_APP_USER)
    var screenTimeAppClassName by nullableString(SCREEN_TIME_APP_CLASS_NAME)

    // ---- Home-screen widget (single) ----
    var xiaomiGestures by bool("XIAOMI_GESTURES")
    // Legacy manual confirmations remain registered solely for old backup compatibility.
    var batterySetupOpened by bool("BATTERY_SETUP_OPENED")
    var batterySetupConfirmed by bool("BATTERY_SETUP_CONFIRMED")
    var autostartSetupOpened by bool("AUTOSTART_SETUP_OPENED")
    var autostartSetupConfirmed by bool("AUTOSTART_SETUP_CONFIRMED")

    var widgetSize by string("WIDGET_SIZE")
    var widgetId by int("WIDGET_ID", -1)
    var pendingWidgetId by int("PENDING_WIDGET_ID", -1)
    var widgetEnabled by bool("WIDGET_ENABLED")
    var widgetProviderPackage by string("WIDGET_PROVIDER_PACKAGE")
    var widgetProviderClass by string("WIDGET_PROVIDER_CLASS")

    // ---- Home slots (1..8): app, pinned shortcut or folder ----
    // Historical key scheme: APP_NAME_1..8, APP_PACKAGE_1..8, ...

    fun getAppName(location: Int): String = slotString("APP_NAME", location)
    fun getAppPackage(location: Int): String = slotString("APP_PACKAGE", location)
    fun getAppActivityClassName(location: Int): String = slotString("APP_ACTIVITY_CLASS_NAME", location)
    fun getAppUser(location: Int): String = slotString("APP_USER", location)
    fun getShortcutId(location: Int): String = slotString("SHORTCUT_ID", location)
    fun getIsShortcut(location: Int): Boolean =
        location in 1..HOME_SLOTS && prefs.getBoolean("IS_SHORTCUT_$location", false)

    fun setAppName(location: Int, value: String) = setSlotString("APP_NAME", location, value)
    fun setAppPackage(location: Int, value: String) = setSlotString("APP_PACKAGE", location, value)
    fun setAppActivityClassName(location: Int, value: String?) =
        setSlotString("APP_ACTIVITY_CLASS_NAME", location, value.orEmpty())

    fun setAppUser(location: Int, value: String) = setSlotString("APP_USER", location, value)
    fun setShortcutId(location: Int, value: String) = setSlotString("SHORTCUT_ID", location, value)
    fun setIsShortcut(location: Int, value: Boolean) {
        if (location in 1..HOME_SLOTS) prefs.edit { putBoolean("IS_SHORTCUT_$location", value) }
    }

    private fun slotString(prefix: String, location: Int): String =
        if (location in 1..HOME_SLOTS) prefs.getString("${prefix}_$location", "").orEmpty() else ""

    private fun setSlotString(prefix: String, location: Int, value: String) {
        if (location in 1..HOME_SLOTS) prefs.edit { putString("${prefix}_$location", value) }
    }

    /** Writes every app/shortcut field of a home slot in a single atomic edit. */
    fun setHomeApp(
        location: Int,
        name: String,
        pkg: String,
        user: String,
        activityClassName: String?,
        isShortcut: Boolean,
        shortcutId: String,
    ) {
        if (location !in 1..HOME_SLOTS) return
        prefs.edit {
            putString("APP_NAME_$location", name)
            putString("APP_PACKAGE_$location", pkg)
            putString("APP_USER_$location", user)
            putString("APP_ACTIVITY_CLASS_NAME_$location", activityClassName.orEmpty())
            putBoolean("IS_SHORTCUT_$location", isShortcut)
            putString("SHORTCUT_ID_$location", shortcutId)
        }
    }

    fun updateAppActivityClassName(packageName: String, activityClassName: String) {
        for (i in 1..HOME_SLOTS) {
            if (getAppPackage(i) == packageName) setAppActivityClassName(i, activityClassName)
        }
        if (clockAppPackage == packageName) clockAppClassName = activityClassName
        if (calendarAppPackage == packageName) calendarAppClassName = activityClassName
        if (screenTimeAppPackage == packageName) screenTimeAppClassName = activityClassName
        if (appPackageSwipeLeft == packageName) appActivityClassNameSwipeLeft = activityClassName
        if (appPackageSwipeRight == packageName) appActivityClassNameRight = activityClassName
    }

    fun getAppRenameLabel(appPackage: String): String = prefs.getString(appPackage, "").orEmpty()
    /** Resolve the current drawer alias instead of the label captured when pinning. */
    fun getHomeAppDisplayName(location: Int): String {
        val renamed = if (getIsShortcut(location)) {
            getShortcutRenameLabel(getAppPackage(location), getAppUser(location), getShortcutId(location))
        } else {
            getAppRenameLabel(getAppPackage(location))
        }
        return renamed.ifBlank { getAppName(location) }
    }

    fun setAppRenameLabel(appPackage: String, renameLabel: String) = prefs.edit { putString(appPackage, renameLabel) }

    fun getShortcutRenameLabel(packageName: String, user: String, shortcutId: String): String =
        prefs.getString("SHORTCUT_RENAME_$packageName|$user|$shortcutId", null)
            ?: getAppRenameLabel(shortcutId) // Existing backups used only the shortcut ID.

    fun setShortcutRenameLabel(packageName: String, user: String, shortcutId: String, label: String) =
        prefs.edit { putString("SHORTCUT_RENAME_$packageName|$user|$shortcutId", label) }

    // ---- Shortcut-icon slots (0..7, right column) ----

    fun getShortcutIconIndex(slot: Int): Int =
        prefs.getInt("SHORTCUT_ICON_INDEX_$slot", Constants.SHORTCUT_DEFAULT_ICONS[slot])

    fun setShortcutIconIndex(slot: Int, index: Int) = prefs.edit { putInt("SHORTCUT_ICON_INDEX_$slot", index) }

    // Legacy configurations derive the default action from the original slot.
    // Persist it when moving an icon so that its behavior travels with its glyph.
    fun getShortcutDefaultAction(slot: Int): Int = prefs.getInt("SHORTCUT_DEFAULT_ACTION_$slot", slot)

    fun resetShortcutIcon(slot: Int) = prefs.edit {
        remove("SHORTCUT_PKG_$slot")
        remove("SHORTCUT_CLS_$slot")
        remove("SHORTCUT_USR_$slot")
        remove("SHORTCUT_LBL_$slot")
        remove("SHORTCUT_DEFAULT_ACTION_$slot")
        remove("SHORTCUT_ICON_INDEX_$slot")
    }

    fun getShortcutTargetPackage(slot: Int): String = prefs.getString("SHORTCUT_PKG_$slot", "").orEmpty()
    fun getShortcutTargetClassName(slot: Int): String = prefs.getString("SHORTCUT_CLS_$slot", "").orEmpty()
    fun getShortcutTargetUser(slot: Int): String = prefs.getString("SHORTCUT_USR_$slot", "").orEmpty()
    fun getShortcutTargetLabel(slot: Int): String = prefs.getString("SHORTCUT_LBL_$slot", "").orEmpty()

    fun setShortcutTarget(slot: Int, packageName: String, className: String?, user: String, label: String) =
        prefs.edit {
            putString("SHORTCUT_PKG_$slot", packageName)
            putString("SHORTCUT_CLS_$slot", className.orEmpty())
            putString("SHORTCUT_USR_$slot", user)
            putString("SHORTCUT_LBL_$slot", label)
        }

    fun clearShortcutTarget(slot: Int) = prefs.edit {
        remove("SHORTCUT_PKG_$slot")
        remove("SHORTCUT_CLS_$slot")
        remove("SHORTCUT_USR_$slot")
        remove("SHORTCUT_LBL_$slot")
    }

    // ---- Folders (app groups) ----

    private val folderCacheLock = Any()
    private var folderCacheJson: String? = null
    private var folderCache: List<Folder> = emptyList()

    var folders: MutableList<Folder>
        get() = synchronized(folderCacheLock) {
            val json = prefs.getString("FOLDERS", "")
            if (json != folderCacheJson) {
                folderCache = Folder.listFromJson(json)
                folderCacheJson = json
            }
            // Callers edit drafts before saving. Never expose cached mutable data.
            folderCache.mapTo(ArrayList(folderCache.size)) { it.copy(apps = it.apps.toMutableList()) }
        }
        set(value) = prefs.edit { putString("FOLDERS", Folder.listToJson(value)) }

    fun getFolder(id: String): Folder? = folders.firstOrNull { it.id == id }

    fun findLockedFolder(appKey: String, isUnlocked: (Folder) -> Boolean): Folder? = synchronized(folderCacheLock) {
        val json = prefs.getString("FOLDERS", "")
        if (json != folderCacheJson) {
            folderCache = Folder.listFromJson(json)
            folderCacheJson = json
        }
        folderCache.firstOrNull { it.locked && appKey in it.apps && !isUnlocked(it) }
            ?.let { it.copy(apps = it.apps.toMutableList()) }
    }

    // Inserts the folder or replaces the existing one with the same id.
    fun upsertFolder(folder: Folder) {
        folders = folders.also { list ->
            val idx = list.indexOfFirst { it.id == folder.id }
            if (idx >= 0) list[idx] = folder else list.add(folder)
        }
    }

    fun deleteFolder(id: String) {
        folders = folders.filterNot { it.id == id }.toMutableList()
        // Free any home slot that pointed at the deleted folder.
        for (i in 1..HOME_SLOTS) if (getIsFolder(i) && getFolderIdAt(i) == id) clearHomeSlot(i)
    }

    /**
     * Moves a group one visible position up or down. Groups for which [isVisible] is false
     * (e.g. all members uninstalled, so the drawer hides them) are skipped, so every move
     * produces a visible change. Returns true when the order changed.
     */
    fun moveFolder(id: String, up: Boolean, isVisible: (Folder) -> Boolean = { true }): Boolean {
        val list = folders
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) return false
        val range = if (up) (from - 1 downTo 0) else (from + 1 until list.size)
        val target = range.firstOrNull { isVisible(list[it]) } ?: return false
        return moveFolderTo(id, list[target].id, after = !up)
    }

    fun moveFolderTo(id: String, targetId: String, after: Boolean): Boolean {
        val list = folders
        val from = list.indexOfFirst { it.id == id }
        val target = list.indexOfFirst { it.id == targetId }
        if (from < 0 || target < 0 || from == target) return false
        val insertion = target - (if (from < target) 1 else 0) + (if (after) 1 else 0)
        if (from == insertion) return false
        list.add(insertion, list.removeAt(from))
        folders = list
        return true
    }

    /** Reorders visible members while leaving hidden or unavailable members in their slots. */
    fun moveFolderApp(
        folderId: String,
        appKey: String,
        targetKey: String,
        after: Boolean,
        visibleKeys: List<String>,
    ): Boolean {
        val list = folders
        val folder = list.firstOrNull { it.id == folderId } ?: return false
        val visible = visibleKeys.toSet()
        val positions = folder.apps.indices.filter { folder.apps[it] in visible }
        val ordered = positions.map { folder.apps[it] }.toMutableList()
        val from = ordered.indexOf(appKey)
        val target = ordered.indexOf(targetKey)
        if (from < 0 || target < 0 || from == target) return false
        val insertion = target - (if (from < target) 1 else 0) + (if (after) 1 else 0)
        if (from == insertion) return false
        val moved = ordered.removeAt(from)
        ordered.add(insertion, moved)
        positions.forEachIndexed { index, slot -> folder.apps[slot] = ordered[index] }
        folders = list
        return true
    }

    fun moveFolderApp(folderId: String, appKey: String, up: Boolean, visibleKeys: List<String>): Boolean {
        val ordered = folders.firstOrNull { it.id == folderId }?.apps
            ?.filter { it in visibleKeys.toSet() } ?: return false
        val index = ordered.indexOf(appKey)
        val targetIndex = if (up) index - 1 else index + 1
        if (index < 0 || targetIndex !in ordered.indices) return false
        return moveFolderApp(folderId, appKey, ordered[targetIndex], after = !up, visibleKeys = visibleKeys)
    }

    // Toggles an app's membership in a folder and persists the change.
    fun toggleAppInFolder(folderId: String, appKey: String) {
        val list = folders
        val folder = list.firstOrNull { it.id == folderId } ?: return
        if (!folder.apps.remove(appKey)) folder.apps.add(appKey)
        folders = list
    }

    // ---- Home-slot folders ----
    // A home slot can hold a folder instead of an app/shortcut. We reuse the slot's
    // name field for the display label and flag it with IS_FOLDER_/FOLDER_ID_.

    fun getIsFolder(location: Int): Boolean = prefs.getBoolean("IS_FOLDER_$location", false)
    fun getFolderIdAt(location: Int): String = prefs.getString("FOLDER_ID_$location", "").orEmpty()

    fun setFolderAt(location: Int, isFolder: Boolean, folderId: String) = prefs.edit {
        putBoolean("IS_FOLDER_$location", isFolder)
        putString("FOLDER_ID_$location", folderId)
    }

    fun assignFolderToHome(location: Int, folder: Folder) {
        setHomeApp(
            location,
            name = folder.name,
            pkg = "",
            user = android.os.Process.myUserHandle().toString(),
            activityClassName = "",
            isShortcut = false,
            shortcutId = "",
        )
        setFolderAt(location, true, folder.id)
    }

    fun clearHomeSlot(location: Int) {
        setAppName(location, "")
        setAppPackage(location, "")
        setFolderAt(location, false, "")
    }

    // ---- Reorder support ----
    // Reads/writes a whole home slot (app, shortcut or folder) atomically. Used to
    // permute slots when the user reorders the home screen, without losing any field.

    fun readHomeSlot(location: Int): HomeSlotData = HomeSlotData(
        name = getAppName(location),
        pkg = getAppPackage(location),
        cls = getAppActivityClassName(location),
        user = getAppUser(location),
        isShortcut = getIsShortcut(location),
        shortcutId = getShortcutId(location),
        isFolder = getIsFolder(location),
        folderId = getFolderIdAt(location),
    )

    fun writeHomeSlot(location: Int, data: HomeSlotData) {
        setHomeApp(location, data.name, data.pkg, data.user, data.cls, data.isShortcut, data.shortcutId)
        setFolderAt(location, data.isFolder, data.folderId)
    }

    fun readIconSlot(slot: Int): IconSlotData = IconSlotData(
        iconIndex = getShortcutIconIndex(slot),
        defaultAction = getShortcutDefaultAction(slot),
        pkg = getShortcutTargetPackage(slot),
        cls = getShortcutTargetClassName(slot),
        user = getShortcutTargetUser(slot),
        label = getShortcutTargetLabel(slot),
    )

    fun writeIconSlot(slot: Int, data: IconSlotData) = prefs.edit {
        putInt("SHORTCUT_ICON_INDEX_$slot", data.iconIndex)
        putInt("SHORTCUT_DEFAULT_ACTION_$slot", data.defaultAction)
        putString("SHORTCUT_PKG_$slot", data.pkg)
        putString("SHORTCUT_CLS_$slot", data.cls)
        putString("SHORTCUT_USR_$slot", data.user)
        putString("SHORTCUT_LBL_$slot", data.label)
    }

    fun reorderIconSlots(newOrder: List<Int>) {
        require(newOrder.size <= Constants.SHORTCUT_COUNT && newOrder.sorted() == newOrder.indices.toList())
        val snapshot = newOrder.indices.map(::readIconSlot)
        newOrder.forEachIndexed { dest, src -> writeIconSlot(dest, snapshot[src]) }
    }

    fun reduceHomeApps(oldNum: Int, newNum: Int) {
        if (newNum >= oldNum) return
        var currentNum = oldNum
        repeat(oldNum - newNum) {
            val emptyIndex = (1..currentNum).firstOrNull { getAppName(it).isBlank() && !getIsFolder(it) }
            if (emptyIndex != null) {
                for (i in emptyIndex until currentNum) writeHomeSlot(i, readHomeSlot(i + 1))
                writeHomeSlot(currentNum, HomeSlotData("", "", "", "", false, "", false, ""))
            }
            currentNum--
        }
    }

    // ---- Backup / Restore ----

    /** Serializes every stored preference (with its type) to a JSON string. */
    fun exportToJson(): String {
        // Format 1 readers already ignore extra fields on the version entry.
        val source = JSONObject()
            .put("appVersionName", BuildConfig.VERSION_NAME)
            .put("appVersionCode", BuildConfig.VERSION_CODE)
            .put("buildType", BuildConfig.BUILD_TYPE)
            .put("androidSdk", Build.VERSION.SDK_INT)
            .put("manufacturer", Build.MANUFACTURER)
            .put("model", Build.MODEL)
            .put("exportedAtEpochMillis", System.currentTimeMillis())
        val format = JSONObject().put("t", "i").put("v", 1).put("source", source)
        val root = JSONObject().put("BACKUP_FORMAT_VERSION", format)
        // Include effective defaults so restoring a backup does not depend on the
        // defaults shipped by a later app version. Keep dynamic app/slot keys too.
        val snapshot = preferenceReaders.mapValues { (_, read) -> read() }.toMutableMap().apply {
            putAll(prefs.all)
            put("SEARCH_MODE", if (preciseSearchDefaultApplied) storedSearchMode else 0)
            put("PRECISE_SEARCH_DEFAULT_APPLIED", true)
        }
        for ((key, value) in snapshot) {
            val entry = JSONObject()
            when (value) {
                is Boolean -> entry.put("t", "b").put("v", value)
                is Int -> entry.put("t", "i").put("v", value)
                is Long -> entry.put("t", "l").put("v", value)
                is Float -> {
                    if (value.isNaN() || value.isInfinite()) continue
                    entry.put("t", "f").put("v", value.toDouble())
                }

                is String -> entry.put("t", "s").put("v", value)
                is Set<*> -> {
                    val arr = JSONArray()
                    value.filterNotNull().forEach { arr.put(it.toString()) }
                    entry.put("t", "set").put("v", arr)
                }

                else -> continue // unknown type: skip rather than corrupt the backup
            }
            root.put(key, entry)
        }

        val sections = JSONObject()
        context.getSharedPreferences("settings_sections", Context.MODE_PRIVATE).all.forEach { (key, value) ->
            if (value is Boolean) sections.put(key, value)
        }
        root.put("SETTINGS_SECTIONS", JSONObject().put("t", "s").put("v", sections.toString()))

        // Export the custom font file as Base64 if it exists in private storage.
        runCatching {
            val fontFile = File(context.filesDir, CUSTOM_FONT_FILENAME)
            if (fontFile.exists()) {
                val base64 = Base64.encodeToString(fontFile.readBytes(), Base64.NO_WRAP)
                root.put(CUSTOM_FONT_EXPORT_KEY, JSONObject().put("t", "s").put("v", base64))
            }
        }

        return root.toString(2)
    }

    /**
     * Replaces all current preferences with the ones from a previously exported JSON.
     * Lock mode and the screen-time app binding are intentionally reset: both depend
     * on device-specific state (accessibility service, usage-access permission).
     * Returns true on success.
     */
    fun importFromJson(json: String): Boolean = synchronized(importLock) {
        var stagedFont: File? = null
        var savedFont: File? = null
        val fontFile = File(context.filesDir, CUSTOM_FONT_FILENAME)
        val previous = prefs.all
        val sectionStore = context.getSharedPreferences("settings_sections", Context.MODE_PRIVATE)
        val previousSections = sectionStore.all
        var sectionsChanged = false
        var preferencesChanged = false
        var fontChanged = false
        var completed = false
        try {
            val backup = PreferenceBackup.parse(json, preferenceTypes)
            val values = backup.preferences.toMutableMap().apply {
                put(LOCK_MODE, false)
                put("XIAOMI_GESTURES", false)
                // A document tree grant belongs to this installation and cannot be restored from JSON.
                remove("WALLPAPER_SCHEDULE_TOKEN")
                remove("DAILY_WALLPAPER_FOLDER")
                remove("WALLPAPER_EVENING_FOLDER")
                remove("WALLPAPER_EVENING_LAST_PHOTO")
                put("DAILY_WALLPAPER", false)
                remove("DAILY_WALLPAPER_LAST_PHOTO")
                remove("DAILY_WALLPAPER_LAST_DAY")
                put("BATTERY_SETUP_CONFIRMED", false)
                put("AUTOSTART_SETUP_CONFIRMED", false)
                put(SCREEN_TIME_APP_PACKAGE, "")
                put(SCREEN_TIME_APP_USER, "")
                put(SCREEN_TIME_APP_CLASS_NAME, "")
                put("APP_LIST_CACHE", "")
                put("LAST_OPENED_LIMITED_APP", "")
                put("WIDGET_ID", -1)
                put("PENDING_WIDGET_ID", -1)
                // Backups before explicit defaults used 100% when this key was absent.
                putIfAbsent("TEXT_SIZE_SCALE", 1f)
                val size = (get("WIDGET_SIZE") as? String).orEmpty().split(':')
                if (size.size == 3) put("WIDGET_SIZE", "-1:${size[1]}:${size[2]}")
            }
            if (backup.fontBase64.isNotEmpty()) {
                val bytes = Base64.decode(backup.fontBase64, Base64.NO_WRAP)
                require(bytes.size <= PreferenceBackup.MAX_FONT_BYTES)
                stagedFont = File.createTempFile("font-import-", ".tmp", context.filesDir)
                stagedFont.writeBytes(bytes)
                val typeface = android.graphics.Typeface.createFromFile(stagedFont)
                require(typeface != null && typeface != android.graphics.Typeface.DEFAULT)
                values["CUSTOM_FONT_PATH"] = fontFile.absolutePath
            } else {
                values["CUSTOM_FONT_PATH"] = ""
                for (key in listOf("FONT_FAMILY", "HOME_FONT_FAMILY", "DRAWER_FONT_FAMILY")) {
                    if ((values[key] as? String)?.startsWith("custom:") == true) values[key] = ""
                }
            }
            // Keep the original until both the file replacement and preferences succeed.
            if (fontFile.exists()) {
                savedFont = File.createTempFile("font-previous-", ".tmp", context.filesDir)
                check(savedFont.delete() && fontFile.renameTo(savedFont))
            }
            fontChanged = true
            stagedFont?.let { check(it.renameTo(fontFile)) }
            preferencesChanged = true
            check(replacePreferences(values))
            sectionsChanged = true
            check(replaceSectionPreferences(sectionStore, backup.settingsSections))
            completed = true
            true
        } catch (_: Exception) {
            if (preferencesChanged) replacePreferences(previous)
            if (sectionsChanged) replaceSectionPreferences(sectionStore, previousSections)
            if (fontChanged) {
                fontFile.delete()
                savedFont?.let { if (it.renameTo(fontFile)) savedFont = null }
            }
            false
        } finally {
            stagedFont?.delete()
            if (completed || !fontChanged) savedFont?.delete()
        }
    }

    @SuppressLint("UseKtx") // The KTX edit helper discards the commit result needed for rollback.
    private fun replaceSectionPreferences(store: SharedPreferences, values: Map<String, *>): Boolean {
        val editor = store.edit().clear()
        for ((key, value) in values) if (value is Boolean) editor.putBoolean(key, value)
        return editor.commit()
    }

    private fun replacePreferences(values: Map<String, *>): Boolean {
        val editor = prefs.edit().clear()
        for ((key, value) in values) {
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        return editor.commit()
    }

    /** Rebind imported dimensions to the new, device-local widget ID. */
    fun adoptRestoredWidgetSize(id: Int) {
        val size = widgetSize.split(':')
        if (id >= 0 && size.size == 3 && size[0] == "-1") widgetSize = "$id:${size[1]}:${size[2]}"
    }

    fun resetToDefaults() = prefs.edit { clear() }

    // ---- Property-delegate factories ----
    // Each settings property above is declared as `var name by type(KEY, default)`.
    // Getters read straight from SharedPreferences (which caches in memory);
    // setters persist asynchronously via apply().

    private fun <T> preference(
        key: String,
        type: String,
        read: () -> T,
        write: (T) -> Unit,
    ): ReadWriteProperty<Any?, T> {
        preferenceTypes[key] = type
        preferenceReaders[key] = { read() }
        return object : ReadWriteProperty<Any?, T> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): T = read()
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) = write(value)
        }
    }

    private fun bool(key: String, default: Boolean = false) = preference(key, "b",
        { prefs.getBoolean(key, default) }, { value -> prefs.edit { putBoolean(key, value) } })

    private fun int(key: String, default: Int = 0) = preference(key, "i",
        { prefs.getInt(key, default) }, { value -> prefs.edit { putInt(key, value) } })

    private fun long(key: String, default: Long = 0L) = preference(key, "l",
        { prefs.getLong(key, default) }, { value -> prefs.edit { putLong(key, value) } })

    private fun float(key: String, default: Float = 0f) = preference(key, "f",
        { prefs.getFloat(key, default) }, { value -> prefs.edit { putFloat(key, value) } })

    private fun string(key: String, default: String = "") = preference(key, "s",
        { prefs.getString(key, default) ?: default }, { value -> prefs.edit { putString(key, value) } })

    // Missing/null historically read as an empty string; retain backup compatibility.
    private fun nullableString(key: String): ReadWriteProperty<Any?, String?> = preference(key, "s",
        { prefs.getString(key, "").orEmpty() }, { value -> prefs.edit { putString(key, value.orEmpty()) } })

    // Never expose the mutable set owned by SharedPreferences.
    private fun stringSet(key: String): ReadWriteProperty<Any?, MutableSet<String>> = preference(key, "set",
        { prefs.getStringSet(key, null)?.toMutableSet() ?: mutableSetOf() },
        { value -> prefs.edit { putStringSet(key, value.toSet()) } })

}

/** Snapshot of everything stored for a single home slot (1..8). */
data class HomeSlotData(
    val name: String,
    val pkg: String,
    val cls: String,
    val user: String,
    val isShortcut: Boolean,
    val shortcutId: String,
    val isFolder: Boolean,
    val folderId: String,
)

/** Snapshot of everything stored for a single shortcut-icon slot (0..7). */
data class IconSlotData(
    val iconIndex: Int,
    val defaultAction: Int,
    val pkg: String,
    val cls: String,
    val user: String,
    val label: String,
)
