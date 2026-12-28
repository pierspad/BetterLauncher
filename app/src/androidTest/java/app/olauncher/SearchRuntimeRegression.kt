package app.olauncher

import android.app.Instrumentation
import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.text.Spanned
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.ui.AppDrawerAdapter

/** Each query/submit pair runs in one main-thread turn, before a diff can commit. */
fun runSearchRuntimeRegression(
    instrumentation: Instrumentation,
    context: Context,
    test: (String, () -> Unit) -> Unit,
) {
    fun onMain(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { try { block() } catch (error: Throwable) { failure = error } }
        failure?.let { throw it }
    }
    fun adapter(clicked: MutableList<AppModel>) = AppDrawerAdapter(
        Constants.FLAG_LAUNCH_APP, Gravity.START,
        appClickListener = { clicked.add(it) }, appInfoListener = {}, appDeleteListener = {},
        appHideListener = { _, _ -> }, appRenameListener = { _, _ -> },
    )
    fun awaitList(adapter: AppDrawerAdapter, expected: List<AppModel>) {
        val deadline = SystemClock.uptimeMillis() + 5000
        var settled = false
        while (!settled && SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync()
            onMain { settled = adapter.currentList == expected }
            if (!settled) Thread.sleep(10)
        }
        check(settled) { "Unsettled search: ${adapter.currentList}, expected $expected" }
    }
    val camera = AppModel.App("Camera", null, "app.camera", "Main", user = Process.myUserHandle())
    val chrome = camera.copy(appLabel = "Chrome", appPackage = "app.chrome")
    test("Exact Boo auto-launches despite Notebook and duplicate exact names do not") {
        val boo = camera.copy(appLabel = "Boo", appPackage = "app.boo")
        val notebook = camera.copy(appLabel = "Notebook", appPackage = "app.notebook")
        val clicked = mutableListOf<AppModel>()
        lateinit var drawer: AppDrawerAdapter
        onMain {
            drawer = adapter(clicked)
            drawer.setAppList(mutableListOf(boo, notebook))
            drawer.applyFilter("boo")
        }
        awaitList(drawer, listOf(boo, notebook))
        onMain { check(clicked == listOf(boo)) { "Exact Boo was not launched: $clicked" } }
        val otherBoo = boo.copy(appPackage = "other.boo")
        onMain {
            clicked.clear()
            drawer = adapter(clicked)
            drawer.setAppList(mutableListOf(boo, otherBoo, notebook))
            drawer.applyFilter("boo")
        }
        awaitList(drawer, listOf(boo, otherBoo, notebook))
        onMain { check(clicked.isEmpty()) { "Ambiguous exact labels launched: $clicked" } }
    }
    test("Exact Fit waits for app and word prefixes in both search modes") {
        val fit = camera.copy(appLabel = "Fit", appPackage = "app.fit")
        val fitdays = camera.copy(appLabel = "Fitdays", appPackage = "app.fitdays")
        val sparky = camera.copy(appLabel = "Sparky Fitness", appPackage = "app.sparky")
        for (mode in listOf(0, 2)) {
            for (alternative in listOf(fitdays, sparky, sparky.copy(appLabel = "Sparky-Fítness"))) {
                val clicked = mutableListOf<AppModel>()
                lateinit var drawer: AppDrawerAdapter
                onMain {
                    drawer = AppDrawerAdapter(
                        Constants.FLAG_LAUNCH_APP, Gravity.START,
                        appClickListener = { clicked.add(it) }, appInfoListener = {}, appDeleteListener = {},
                        appHideListener = { _, _ -> }, appRenameListener = { _, _ -> },
                        searchModeProvider = { mode },
                    )
                    drawer.setAppList(mutableListOf(fit, alternative))
                    drawer.applyFilter("fit")
                }
                awaitList(drawer, listOf(fit, alternative))
                onMain { check(clicked.isEmpty()) { "Fit interrupted a prefix: $alternative / $mode" } }
                if (alternative == fitdays) {
                    onMain { drawer.applyFilter("fitd") }
                    awaitList(drawer, listOf(fitdays))
                    onMain { check(clicked == listOf(fitdays)) { "Fitdays did not launch: $clicked" } }
                } else {
                    onMain { drawer.launchFirstInList() }
                    onMain { check(clicked == listOf(fit)) { "Manual Fit launch failed: $clicked" } }
                }
            }
        }
    }
    test("Search ranks by quality then usage then label and reads usage once per match") {
        val exact = camera.copy(appLabel = "Fit", appPackage = "rank.exact")
        val days = camera.copy(appLabel = "Fitdays", appPackage = "rank.days")
        val bit = camera.copy(appLabel = "Fitbit", appPackage = "rank.bit")
        val frequentlyUsed = camera.copy(appLabel = "Fitter", appPackage = "rank.frequent")
        val word = camera.copy(appLabel = "Sparky Fitness", appPackage = "rank.word")
        val calls = mutableListOf<AppModel>()
        lateinit var drawer: AppDrawerAdapter
        onMain {
            drawer = AppDrawerAdapter(
                Constants.FLAG_LAUNCH_APP, Gravity.START,
                appClickListener = { error("Ranking test must not launch") }, appInfoListener = {}, appDeleteListener = {},
                appHideListener = { _, _ -> }, appRenameListener = { _, _ -> },
                usageProvider = { calls.add(it); if (it == frequentlyUsed || it == word) 100 else 0 },
            )
            drawer.allowAutoLaunch = false
            drawer.setAppList(mutableListOf(camera, word, days, exact, bit, frequentlyUsed))
            drawer.applyFilter("fit")
        }
        awaitList(drawer, listOf(exact, frequentlyUsed, bit, days, word))
        onMain {
            check(calls.size == 5 && calls.toSet() == setOf(exact, days, bit, frequentlyUsed, word)) {
                "Usage should be fetched once per matching item: $calls"
            }
        }
    }
    test("Locked folder serialization preserves policy and defaults old folders safely") {
        val folder = app.olauncher.data.Folder("private", "Private", mutableListOf("app.boo|user"), true, 0)
        val restored = app.olauncher.data.Folder.listFromJson(app.olauncher.data.Folder.listToJson(listOf(folder))).single()
        check(restored == folder)
        check(!app.olauncher.helper.FolderLock.isUnlocked(restored))
        val legacy = app.olauncher.data.Folder.listFromJson("""[{"id":"old","name":"Old","apps":[]}]""").single()
        check(!legacy.locked && legacy.unlockMinutes == 5 && !legacy.showAppsOnlyInGroup)
        val oldPolicy = app.olauncher.data.Folder.listFromJson(
            """[{"id":"old","name":"Old","locked":true,"hideAppsWhenLocked":false}]""").single()
        check(oldPolicy.locked && !oldPolicy.showAppsOnlyInGroup)

        folder.showAppsOnlyInGroup = true
        check(app.olauncher.data.Folder.listFromJson(app.olauncher.data.Folder.listToJson(listOf(folder))).single().showAppsOnlyInGroup)
    }
    test("Unprotected groups can hide flat drawer duplicates without hiding search results") {
        val folder = app.olauncher.data.Folder("category", "Category",
            mutableListOf(camera.appPackage + "|" + camera.user))
        val padding = AppModel.App("", null, "", "", user = Process.myUserHandle())
        val grouped = listOf(AppModel.GroupsSection(false), AppModel.FolderHeader(folder.id, folder.name),
            camera.copy(drawerGroupId = folder.id), AppModel.GroupsDivider)
        lateinit var drawer: AppDrawerAdapter
        onMain {
            drawer = adapter(mutableListOf())
            drawer.allowAutoLaunch = false
            drawer.setAppList(mutableListOf(camera, chrome), listOf(folder))
        }
        awaitList(drawer, grouped + listOf(camera, chrome, padding))
        onMain { folder.showAppsOnlyInGroup = true; drawer.updateGroups(listOf(folder)) }
        awaitList(drawer, grouped + listOf(chrome, padding))
        onMain { drawer.applyFilter("camera") }
        awaitList(drawer, listOf(camera))
        onMain { drawer.applyFilter(""); drawer.updateGroups(emptyList()) }
        awaitList(drawer, listOf(camera, chrome, padding))
    }
    test("Private folder members follow lock state in search and stay inside their group") {
        val clicked = mutableListOf<AppModel>()
        val folder = app.olauncher.data.Folder("private", "Private",
            mutableListOf(camera.appPackage + "|" + camera.user), locked = true)
        val padding = AppModel.App("", null, "", "", user = Process.myUserHandle())
        fun header(unlocked: Boolean = false) = AppModel.FolderHeader(folder.id, folder.name, protected = true, unlocked = unlocked)
        lateinit var drawer: AppDrawerAdapter
        onMain {
            drawer = adapter(clicked)
            drawer.allowAutoLaunch = false
            drawer.setAppList(mutableListOf(camera, chrome), listOf(folder))
            drawer.applyFilter("camera")
        }
        awaitList(drawer, emptyList())
        onMain { drawer.launchFirstInList(); drawer.applyFilter("") }
        awaitList(drawer, listOf(AppModel.GroupsSection(false), header(), AppModel.GroupsDivider, chrome, padding))
        try {
            onMain {
                app.olauncher.helper.FolderLock.grantUnlock(folder.id, 0)
                drawer.updateGroups(listOf(folder))
            }
            awaitList(drawer, listOf(AppModel.GroupsSection(false), header(true), camera.copy(drawerGroupId = folder.id),
                AppModel.GroupsDivider, chrome, padding))
            onMain { drawer.applyFilter("camera") }
            awaitList(drawer, listOf(camera))
            onMain {
                app.olauncher.helper.FolderLock.relock(folder.id)
                drawer.updateGroups(listOf(folder))
            }
            awaitList(drawer, emptyList())
            // A second unlocked group must not leak membership from a locked one.
            onMain {
                val shared = app.olauncher.data.Folder("shared", "Shared", folder.apps.toMutableList())
                drawer.updateGroups(listOf(folder, shared))
                drawer.applyFilter("")
            }
            awaitList(drawer, listOf(AppModel.GroupsSection(false), header(),
                AppModel.FolderHeader("shared", "Shared"), AppModel.GroupsDivider, chrome, padding))
        } finally {
            onMain { app.olauncher.helper.FolderLock.relock(folder.id) }
        }
    }
    test("Enter uses computed query results before async diff commits") {
        val clicked = mutableListOf<AppModel>()
        lateinit var drawer: AppDrawerAdapter
        onMain {
            drawer = adapter(clicked)
            drawer.allowAutoLaunch = false
            drawer.setAppList(mutableListOf(chrome, camera))
            drawer.applyFilter("camera")
            drawer.launchFirstInList()
            check(clicked == listOf(camera)) { "Enter launched stale results: $clicked" }
        }
        awaitList(drawer, listOf(camera))
    }
    test("Enter opens first contact or setting instead of skipping it") {
        val contact = AppModel.Contact("Alice", "content://contacts/lookup/alice")
        val setting = AppModel.SettingTile("Wi-Fi", "android.settings.WIFI_SETTINGS")
        for ((item, query) in listOf(contact to "alice", setting to "wi")) {
            val clicked = mutableListOf<AppModel>()
            lateinit var drawer: AppDrawerAdapter
            onMain {
                drawer = adapter(clicked)
                drawer.allowAutoLaunch = false
                drawer.setAppList(mutableListOf(camera))
                drawer.setSearchSources(listOf(item))
                drawer.applyFilter(query)
                drawer.launchFirstInList()
                check(clicked == listOf(item)) { "Enter skipped ${item.appLabel}: $clicked" }
            }
            awaitList(drawer, listOf(item))
        }
    }
    test("manual submit and later automatic commit launch a query only once") {
        val clicked = mutableListOf<AppModel>()
        lateinit var drawer: AppDrawerAdapter
        onMain {
            drawer = adapter(clicked)
            drawer.setAppList(mutableListOf(camera, chrome))
            drawer.applyFilter("camera")
            drawer.launchFirstInList()
        }
        awaitList(drawer, listOf(camera))
        onMain {
            drawer.launchFirstInList()
            drawer.setSearchSources(emptyList())
        }
        instrumentation.waitForIdleSync()
        onMain { check(clicked == listOf(camera)) { "Duplicate launch: $clicked" } }
    }
    test("query changes rebind highlights even when matching rows do not change") {
        val clicked = mutableListOf<AppModel>()
        lateinit var drawer: AppDrawerAdapter
        lateinit var holder: RecyclerView.ViewHolder
        onMain {
            drawer = adapter(clicked)
            drawer.allowAutoLaunch = false
            drawer.setAppList(mutableListOf(camera, chrome))
            drawer.applyFilter("c")
        }
        awaitList(drawer, listOf(camera, chrome))
        onMain {
            holder = drawer.onCreateViewHolder(FrameLayout(android.view.ContextThemeWrapper(context, R.style.AppTheme)), AppDrawerAdapter.VIEW_TYPE_APP)
            drawer.onBindViewHolder(holder, 0)
            drawer.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
                override fun onItemRangeChanged(start: Int, count: Int, payload: Any?) {
                    if (start == 0 && count > 0) drawer.onBindViewHolder(holder, 0, mutableListOf(payload ?: Unit))
                }
            })
            // Both labels still match, with the same ranking and identities.
            drawer.applyFilter(" C")
        }
        awaitList(drawer, listOf(camera, chrome))
        onMain { drawer.applyFilter("") }
        awaitList(drawer, listOf(camera, chrome) + AppModel.App("", null, "", "", user = Process.myUserHandle()))
        onMain {
            val title = holder.itemView.findViewById<TextView>(R.id.appTitle).text as Spanned
            check(title.getSpans(0, title.length, UnderlineSpan::class.java).isEmpty()) {
                "Clearing a query retained stale highlights: $title"
            }
        }
    }
    test("search sources loaded while query is blank still match subsequent searches") {
        val clicked = mutableListOf<AppModel>()
        val setting = AppModel.SettingTile("Wi-Fi", "android.settings.WIFI_SETTINGS")
        lateinit var drawer: AppDrawerAdapter
        onMain {
            drawer = adapter(clicked)
            drawer.allowAutoLaunch = false
            drawer.setAppList(mutableListOf(camera))
            drawer.setSearchSources(listOf(setting))
            drawer.applyFilter("wi")
        }
        awaitList(drawer, listOf(setting))
    }
}
