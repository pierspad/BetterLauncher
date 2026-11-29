package app.olauncher

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.olauncher.helper.FontHelper
import app.olauncher.ui.SettingsFragment

/** Debug-only host for lifecycle regressions that must not launch the launcher UI. */
class SettingsLifecycleHostActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        FontHelper.reload(this)
        FontHelper.install(this)
        super.onCreate(savedInstanceState)
        if (!intent.getBooleanExtra(REGRESSION_EXTRA, false)) {
            finishAndRemoveTask()
            return
        }
        if (savedInstanceState == null) {
            wasDestroyedWithoutView = false
            val fragment = SettingsFragment()
            fragment.lifecycle.addObserver(LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY) {
                    wasDestroyedWithoutView = fragment.view == null
                }
            })
            supportFragmentManager.beginTransaction()
                .add(fragment, SETTINGS_TAG)
                .setMaxLifecycle(fragment, Lifecycle.State.CREATED)
                .commitNow()
            supportFragmentManager.beginTransaction()
                .remove(fragment)
                .commitNow()
        }
    }

    companion object {
        const val REGRESSION_EXTRA = "app.olauncher.REGRESSION_HOST"
        private const val SETTINGS_TAG = "settings-lifecycle-regression"

        @Volatile
        var wasDestroyedWithoutView: Boolean = false
    }
}
