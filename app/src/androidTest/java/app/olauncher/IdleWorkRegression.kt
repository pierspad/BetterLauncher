package app.olauncher

import android.app.Instrumentation
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.widget.TextView
import androidx.lifecycle.Observer
import app.olauncher.data.Folder
import app.olauncher.data.Prefs
import app.olauncher.helper.FolderLock
import app.olauncher.ui.HomeIconLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

fun runIdleWorkRegression(instrumentation: Instrumentation, context: Context) {
    fun onMain(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { runCatching(block).onFailure { failure = it } }
        failure?.let { throw it }
    }

    val first = Folder("expiry-first", "First", locked = true)
    val second = Folder("expiry-second", "Second", locked = true)
    val unlimited = Folder("expiry-unlimited", "Unlimited", locked = true)
    val expired = CountDownLatch(1)
    var notifications = 0
    val observer = Observer<Unit> {
        notifications++
        if (!FolderLock.isUnlocked(first) && !FolderLock.isUnlocked(second) && FolderLock.isUnlocked(unlimited)) {
            expired.countDown()
        }
    }
    try {
        onMain {
            FolderLock.changes.observeForever(observer)
            FolderLock.grantUnlock(first.id, 80)
            FolderLock.grantUnlock(second.id, 180)
            FolderLock.grantUnlock(unlimited.id, 0)
            check(FolderLock.isUnlocked(first) && FolderLock.isUnlocked(second))
        }
        check(expired.await(5, TimeUnit.SECONDS)) { "Finite unlocks must expire without expiring unlimited unlocks" }
        onMain {
            check(FolderLock.isUnlocked(unlimited))
            val before = notifications
            FolderLock.relock(unlimited.id)
            check(!FolderLock.isUnlocked(unlimited) && notifications == before + 1)
            FolderLock.grantUnlock(first.id, 0)
            FolderLock.grantUnlock(second.id, 0)
            FolderLock.relockAll() // Screen-off uses this same path.
            check(!FolderLock.isUnlocked(first) && !FolderLock.isUnlocked(second))
            FolderLock.changes.removeObserver(observer)
            FolderLock.grantUnlock(first.id, 50)
        }
        val inactiveNotifications = notifications
        Thread.sleep(100)
        onMain {
            check(notifications == inactiveNotifications && !FolderLock.isUnlocked(first))
            FolderLock.changes.observeForever(observer)
        }
    } finally {
        onMain {
            FolderLock.changes.removeObserver(observer)
            FolderLock.relockAll()
        }
    }

    val prefs = Prefs(context)
    val original = prefs.folders
    try {
        prefs.folders = mutableListOf(Folder("cache", "Saved", mutableListOf("app.one")))
        val draft = prefs.folders
        draft.single().name = "Unsaved"
        draft.single().apps.clear()
        draft.clear()
        check(prefs.folders.single().name == "Saved" && prefs.folders.single().apps == listOf("app.one"))
        Prefs(context).folders = mutableListOf(Folder("new", "External update"))
        check(prefs.getFolder("cache") == null && prefs.getFolder("new")?.name == "External update")
    } finally {
        prefs.folders = original
    }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val loader = HomeIconLoader(scope)
    val started = CountDownLatch(1)
    val release = CountDownLatch(1)
    val returned = CountDownLatch(1)
    lateinit var view: TextView
    val cached = ColorDrawable(Color.GREEN)
    try {
        onMain {
            view = TextView(context)
            loader.bind(view, null) {
                check(Looper.myLooper() != Looper.getMainLooper()) { "Cold icons must load off the UI thread" }
                started.countDown()
                try {
                    check(release.await(5, TimeUnit.SECONDS))
                    ColorDrawable(Color.RED)
                } finally { returned.countDown() }
            }
        }
        check(started.await(5, TimeUnit.SECONDS))
        onMain {
            loader.bind(view, cached) { error("Cached icons must not reload") }
            check(view.compoundDrawables[0] === cached)
        }
        release.countDown()
        check(returned.await(5, TimeUnit.SECONDS))
        Thread.sleep(100)
        onMain { check(view.compoundDrawables[0] === cached) { "A stale load replaced a rebound home icon" } }
    } finally {
        release.countDown()
        onMain { loader.clear(); scope.cancel() }
    }
}
