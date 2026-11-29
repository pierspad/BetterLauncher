package app.olauncher.ui

import android.widget.TextView
import androidx.core.content.ContextCompat
import app.olauncher.R
import app.olauncher.helper.dpToPx

/** Unknown OEM permissions have no status indicator, including after a previous known result. */
internal fun TextView.setDetectedStatus(label: String, allowed: Boolean?) {
    text = label
    contentDescription = if (allowed == null) label else context.getString(R.string.setting_state, label,
        context.getString(if (allowed) R.string.setup_complete else R.string.setup_pending))
    val indicator = allowed?.let {
        ContextCompat.getDrawable(context, if (it) R.drawable.ic_step_done else R.drawable.ic_step_pending)
    }
    setCompoundDrawablesRelativeWithIntrinsicBounds(compoundDrawablesRelative[0], null, indicator, null)
    compoundDrawablePadding = 12.dpToPx()
}
