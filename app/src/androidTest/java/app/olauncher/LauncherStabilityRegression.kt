package app.olauncher

import android.app.Activity
import android.app.Application
import android.app.Instrumentation
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import app.olauncher.data.Constants

/** Exercises the actual HOME activity and preserves the phone's selected launcher. */
fun runLauncherStabilityRegression(instrumentation: Instrumentation) {
    val context = instrumentation.targetContext
    val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    fun resolvedHome() = context.packageManager.resolveActivity(homeIntent, 0)?.activityInfo?.let {
        ComponentName(it.packageName, it.name)
    }
    val preferredBefore = resolvedHome()
    // Use the HOME category so Android places this instance in the real Home task.
    // A generic explicit launch may be replaced when a later HOME intent reparents it.
    val activity = instrumentation.startActivitySync(Intent(homeIntent)
        .setComponent(ComponentName(context, MainActivity::class.java))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
    var replacements = 0
    val callbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, state: Bundle?) { if (activity is MainActivity) replacements++ }
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
    fun main(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { try { block() } catch (error: Throwable) { failure = error } }
        failure?.let { throw it }
    }
    main { activity.application.registerActivityLifecycleCallbacks(callbacks) }
    try {
        main {
            val result = MainActivity::class.java.getDeclaredMethod("onActivityResult",
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Intent::class.java).apply { isAccessible = true }
            result.invoke(activity, Constants.REQUEST_CODE_LAUNCHER_SELECTOR, Activity.RESULT_OK, null)
            check(resolvedHome() == preferredBefore) { "Confirming the HOME role cleared the selected launcher" }
            result.invoke(activity, Constants.REQUEST_CODE_LAUNCHER_SELECTOR, Activity.RESULT_CANCELED, null)
            check(resolvedHome() == preferredBefore) { "Canceling the HOME role changed the selected launcher" }
        }
        if (preferredBefore?.packageName == context.packageName) {
            repeat(5) {
                context.startActivity(Intent(homeIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                instrumentation.waitForIdleSync()
                main { check(!activity.isDestroyed && !activity.isFinishing) { "HOME replaced or closed the launcher" } }
            }
        }
        // The former theme poll recreated the activity after 200 ms. Observe several
        // seconds of real clock ticks and resumed lifecycle without any replacement.
        repeat(10) {
            Thread.sleep(1_000)
            main {
                check(!activity.isDestroyed && !activity.isFinishing && replacements == 0) {
                    "Launcher restarted while idle: replacements=$replacements"
                }
                check(resolvedHome() == preferredBefore) { "The selected launcher changed while idle" }
            }
        }
    } finally {
        main { activity.application.unregisterActivityLifecycleCallbacks(callbacks) }
    }
}
