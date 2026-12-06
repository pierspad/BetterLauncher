package app.olauncher

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import app.olauncher.helper.scrimColor
import app.olauncher.helper.getColorFromAttr

/** Resource selection must stay dark even when an OEM supplies a daytime configuration. */
fun runDarkThemeRegression(context: Context) {
    for (night in listOf(true, false, true)) {
        val configuration = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        val themed = ContextThemeWrapper(context.createConfigurationContext(configuration), R.style.AppTheme)
        val foreground = themed.getColorFromAttr(R.attr.primaryColor)
        val card = themed.getColorFromAttr(R.attr.cardBackgroundColor)
        check(foreground == Color.WHITE && ColorUtils.calculateLuminance(card) < 0.1) {
            "Launcher selected a light palette for night=$night: foreground=${Integer.toHexString(foreground)}, card=${Integer.toHexString(card)}"
        }
        check(themed.obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.isLightTheme)).let {
            try { !it.getBoolean(0, true) } finally { it.recycle() }
        }) { "Launcher advertises a light theme for night=$night" }
        check(themed.scrimColor(255) == Color.BLACK) { "Daytime configuration must not whiten the wallpaper scrim" }
        val dialog = ContextCompat.getColor(themed, R.color.dialogSurface)
        check(Color.alpha(dialog) == 255 && ColorUtils.calculateContrast(foreground, dialog) >= 4.5)
        val action = ContextCompat.getColor(themed, R.color.dialogActionSurface)
        val actionText = ContextCompat.getColor(themed, R.color.dialogActionText)
        check(ColorUtils.calculateContrast(actionText, action) >= 4.5)
        val settings = LayoutInflater.from(themed).inflate(R.layout.fragment_settings, null)
        check(settings.findViewById<TextView>(R.id.swipeLeftApp).currentTextColor == Color.WHITE) {
            "New settings rows must not pick up black text in a daytime configuration"
        }
    }
}
