package app.olauncher

import android.content.Context
import app.olauncher.data.Folder
import app.olauncher.data.Prefs
import app.olauncher.ui.GroupApp
import app.olauncher.ui.GroupAppsSelection

/** Regression coverage for group-local ordering and the narrowed, persisted order lock. */
fun runGroupAppsOrderingRegression(context: Context) {
    val selection = GroupAppsSelection(listOf("pkg.b|u", "pkg.a|u", "pkg.b|u"))
    check(selection.keys == listOf("pkg.b|u", "pkg.a|u")) { "Existing order or duplicate cleanup changed: ${selection.keys}" }

    selection.toggle("pkg.c|u", true)
    selection.toggle("pkg.a|u", false)
    check(selection.keys == listOf("pkg.b|u", "pkg.c|u")) { "Selection edits lost order: ${selection.keys}" }
    check(selection.move("pkg.c|u", "pkg.b|u"))
    check(selection.keys == listOf("pkg.c|u", "pkg.b|u")) { "Drag move did not reorder selected apps: ${selection.keys}" }
    check(!selection.move("pkg.missing|u", "pkg.b|u")) { "Move accepted an app outside the group" }

    val lockedSelection = GroupAppsSelection(listOf("pkg.a|u", "pkg.b|u"), orderLocked = true)
    check(!lockedSelection.move("pkg.a|u", "pkg.b|u")) { "Locked group accepted a reorder" }
    lockedSelection.toggle("pkg.c|u", true)
    lockedSelection.toggle("pkg.b|u", false)
    check(lockedSelection.keys == listOf("pkg.a|u", "pkg.c|u")) {
        "Order lock blocked membership edits or changed retained order: ${lockedSelection.keys}"
    }

    val displayed = selection.ordered(listOf(
        GroupApp("pkg.z|u", "Zed"),
        GroupApp("pkg.b|u", "Beta"),
        GroupApp("pkg.c|u", "Charlie"),
        GroupApp("pkg.a|u", "Alpha"),
    ))
    check(displayed.map { it.key } == listOf("pkg.c|u", "pkg.b|u", "pkg.z|u", "pkg.a|u")) {
        "Selected order was not presented ahead of remaining apps: ${displayed.map { it.key }}"
    }

    val prefs = Prefs(context)
    val rawPrefs = context.getSharedPreferences("com.pierspad.betterlauncher", Context.MODE_PRIVATE)
    val hadLegacyLock = rawPrefs.contains("HOME_LAYOUT_LOCKED")
    val previousLegacyLock = rawPrefs.getBoolean("HOME_LAYOUT_LOCKED", false)
    val hadGroupLock = rawPrefs.contains("DRAWER_GROUP_ORDER_LOCKED")
    val previousGroupLock = rawPrefs.getBoolean("DRAWER_GROUP_ORDER_LOCKED", false)
    val previousFolders = prefs.folders
    rawPrefs.edit().remove("DRAWER_GROUP_ORDER_LOCKED").apply()
    prefs.homeLayoutLocked = true
    check(Prefs(context).drawerGroupOrderLocked) { "Legacy lock value was not migrated to the group-order lock" }
    prefs.drawerGroupOrderLocked = false
    check(!Prefs(context).drawerGroupOrderLocked) { "Explicit new lock value did not override the legacy value" }

    val first = Folder("first", "First", mutableListOf("hidden|u", "pkg.a|u", "missing|u", "pkg.b|u"))
    val second = Folder("second", "Second", mutableListOf("pkg.c|u", "pkg.d|u"))
    prefs.folders = mutableListOf(first, second)
    val visibleFirstGroup = listOf("pkg.a|u", "pkg.b|u")
    check(prefs.moveFolderApp("first", "pkg.a|u", "pkg.b|u", after = true, visibleKeys = visibleFirstGroup)) {
        "Same-group reorder was rejected"
    }
    check(!prefs.moveFolderApp("first", "pkg.a|u", "pkg.c|u", after = true, visibleKeys = visibleFirstGroup + "pkg.c|u")) {
        "Cross-group reorder was accepted"
    }
    val persisted = prefs.folders
    check(persisted[0].apps == listOf("hidden|u", "pkg.b|u", "missing|u", "pkg.a|u")) {
        "Reorder lost unavailable member slots/order: ${persisted[0].apps}"
    }
    check(persisted[1].apps == listOf("pkg.c|u", "pkg.d|u")) { "Other group order changed: ${persisted[1].apps}" }
    val roundTripped = Folder.listFromJson(Folder.listToJson(persisted))
    check(roundTripped[0].apps == persisted[0].apps) { "Group app order was not persisted: ${roundTripped[0].apps}" }

    prefs.homeLayoutLocked = false
    check(!Prefs(context).drawerGroupOrderLocked) { "Legacy migration overrode an explicit new preference" }
    prefs.folders = previousFolders
    rawPrefs.edit().apply {
        if (hadLegacyLock) putBoolean("HOME_LAYOUT_LOCKED", previousLegacyLock) else remove("HOME_LAYOUT_LOCKED")
        if (hadGroupLock) putBoolean("DRAWER_GROUP_ORDER_LOCKED", previousGroupLock) else remove("DRAWER_GROUP_ORDER_LOCKED")
    }.apply()
}
