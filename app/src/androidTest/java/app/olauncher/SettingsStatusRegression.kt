package app.olauncher

import android.content.Context
import android.view.ContextThemeWrapper
import android.widget.TextView
import app.olauncher.ui.setDetectedStatus

fun runSettingsStatusRegression(context: Context) {
    val view = TextView(ContextThemeWrapper(context, R.style.AppTheme))
    view.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_battery, 0, 0, 0)
    val startIcon = view.compoundDrawablesRelative[0]
    val label = context.getString(R.string.autostart_settings)
    for (state in listOf(null, true, null, false, null)) {
        view.setDetectedStatus(label, state)
        check(view.text.toString() == label)
        check(view.compoundDrawablesRelative[0] === startIcon) { "The permission shortcut lost its leading icon" }
        check((view.compoundDrawablesRelative[2] == null) == (state == null)) {
            "Unknown permission status must not show a pending or completed indicator"
        }
        if (state == null) check(view.contentDescription == label) { "Unknown status should not be announced as pending" }
    }
}
