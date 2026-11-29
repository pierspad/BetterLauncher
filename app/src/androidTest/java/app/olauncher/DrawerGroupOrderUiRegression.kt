package app.olauncher

import android.content.Context
import android.os.Process
import android.view.ContextThemeWrapper
import android.view.Gravity
import androidx.recyclerview.widget.RecyclerView
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.data.Folder
import app.olauncher.ui.AppDrawerAdapter
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Exercises the real drawer row binding and its custom accessibility reorder actions. */
fun runDrawerGroupOrderUiRegression(context: Context, instrumentation: android.app.Instrumentation) {
    fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }
    val themed = ContextThemeWrapper(context, R.style.AppTheme)
    val user = Process.myUserHandle()
    val sharedKey = "app.shared|$user"
    val shared = AppModel.App("Shared", null, "app.shared", "Main", user = user)
    val apps = mutableListOf<AppModel>(
        shared,
        AppModel.App("Alpha", null, "app.alpha", "Main", user = user),
        AppModel.App("Beta", null, "app.beta", "Main", user = user),
        AppModel.App("Charlie", null, "app.charlie", "Main", user = user),
        AppModel.App("Ungrouped", null, "app.ungrouped", "Main", user = user),
    )
    val folders = listOf(
        Folder("first", "First", mutableListOf(sharedKey, "app.alpha|$user")),
        Folder("second", "Second", mutableListOf("app.beta|$user", sharedKey, "app.charlie|$user")),
    )
    var reorderEnabled = true
    var searching = false
    val moves = mutableListOf<Triple<String, String, Boolean>>()
    val adapter = AppDrawerAdapter(
        Constants.FLAG_LAUNCH_APP,
        Gravity.START,
        appClickListener = {},
        appInfoListener = {},
        appDeleteListener = {},
        appHideListener = { _, _ -> },
        appRenameListener = { _, _ -> },
        groupedAppOrderEnabled = { reorderEnabled && !searching },
        groupedAppMoveListener = { folderId, key, up -> moves += Triple(folderId, key, up) },
    ).apply { allowAutoLaunch = false }
    val recyclerView = onMain {
        RecyclerView(themed).apply { layoutManager = androidx.recyclerview.widget.LinearLayoutManager(themed) }
    }

    val committed = CountDownLatch(1)
    instrumentation.runOnMainSync {
        recyclerView.adapter = adapter
        adapter.setAppList(apps, folders)
        adapter.updateGroups(folders) { committed.countDown() }
    }
    check(committed.await(5, TimeUnit.SECONDS)) { "Drawer list did not commit in time" }

    fun findRow(folderId: String?, packageName: String, reuse: AppDrawerAdapter.ViewHolder? = null): AppDrawerAdapter.ViewHolder =
        onMain {
            val index = adapter.currentList.indexOfFirst {
                it is AppModel.App && it.drawerGroupId == folderId && it.appPackage == packageName
            }
            check(index >= 0) { "Missing drawer row $folderId/$packageName" }
            val holder = reuse ?: adapter.onCreateViewHolder(recyclerView, adapter.getItemViewType(index)) as AppDrawerAdapter.ViewHolder
            adapter.onBindViewHolder(holder, index)
            holder
        }

    fun actionIds(holder: AppDrawerAdapter.ViewHolder): Map<CharSequence?, Int> = onMain {
        val node = AccessibilityNodeInfoCompat.wrap(holder.itemView.createAccessibilityNodeInfo())
        try {
            node.actionList.associate { it.label to it.id }
        } finally {
            node.recycle()
        }
    }

    val secondGroupShared = findRow("second", "app.shared")
    val availableActions = actionIds(secondGroupShared)
    val upLabel = themed.getString(R.string.move_group_app_up)
    val downLabel = themed.getString(R.string.move_group_app_down)
    val upAction = availableActions.entries.firstOrNull { it.key == upLabel }?.value
        ?: error("Grouped row did not expose Move up")
    val downAction = availableActions.entries.firstOrNull { it.key == downLabel }?.value
        ?: error("Grouped row did not expose Move down")
    onMain {
        check(ViewCompat.performAccessibilityAction(secondGroupShared.itemView, upAction, null))
        check(ViewCompat.performAccessibilityAction(secondGroupShared.itemView, downAction, null))
    }
    check(moves == listOf(
        Triple("second", sharedKey, true),
        Triple("second", sharedKey, false),
    )) { "Accessibility reorder targeted the wrong folder/app: $moves" }

    reorderEnabled = false // The group-order lock disables all reorder affordances.
    val disabledGrouped = findRow("second", "app.shared", secondGroupShared)
    check(disabledGrouped.itemView.findViewById<android.view.View>(R.id.appOrderDragHandle).visibility != android.view.View.VISIBLE) {
        "Locked grouped row still showed the drag handle"
    }
    check(actionIds(disabledGrouped).keys.none { it == upLabel || it == downLabel }) {
        "Locked grouped row still exposed reorder actions"
    }

    reorderEnabled = true
    searching = true
    val searchedGrouped = findRow("second", "app.shared", disabledGrouped)
    check(searchedGrouped.itemView.findViewById<android.view.View>(R.id.appOrderDragHandle).visibility != android.view.View.VISIBLE) {
        "Search result still showed a drag handle"
    }
    check(actionIds(searchedGrouped).keys.none { it == upLabel || it == downLabel }) {
        "Search result still exposed reorder actions"
    }

    searching = false
    val ungrouped = findRow(null, "app.ungrouped", searchedGrouped)
    check(ungrouped.itemView.findViewById<android.view.View>(R.id.appOrderDragHandle).visibility != android.view.View.VISIBLE) {
        "Ungrouped row showed a drag handle"
    }
    check(actionIds(ungrouped).keys.none { it == upLabel || it == downLabel }) {
        "Ungrouped row exposed reorder actions"
    }
    onMain { recyclerView.adapter = null }
}
