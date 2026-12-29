package app.olauncher

import android.app.Instrumentation
import android.content.Context
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Process
import android.util.Xml
import androidx.core.graphics.createBitmap
import app.olauncher.data.Prefs
import app.olauncher.helper.IconManager
import app.olauncher.helper.InstalledIconPacks

fun runInstalledIconPackRegression(instrumentation: Instrumentation, context: Context) {
    val parser = Xml.newPullParser().apply { setInput("""<resources>
        <item component="ComponentInfo{sample.app/.Main}" drawable="first"/>
        <item component="sample.app/sample.app.Other" drawable="second"/>
        <item component="invalid" drawable="ignored"/>
    </resources>""".reader()) }
    val index = InstalledIconPacks.readIndex(parser)
    check(index.drawableFor("sample.app", "sample.app.Main") == "first")
    check(index.drawableFor("sample.app", "sample.app.Other") == "second")
    check(index.drawableFor("sample.app", null) == "first")
    check(index.drawableFor("invalid", null) == null)
    val pack = instrumentation.context.packageName
    InstalledIconPacks.clearCache()
    check(InstalledIconPacks.available(context).none { it.packageName == pack }) {
        "Instrumentation test package must be excluded from icon pack chooser by default"
    }
    check(InstalledIconPacks.available(context, includeTestPackage = true).any { it.packageName == pack }) {
        "A resource-only installed icon pack must be discoverable"
    }
    fun color(icon: Drawable?): Int {
        val image = createBitmap(48, 48)
        checkNotNull(icon).apply { setBounds(0, 0, 48, 48); draw(Canvas(image)) }
        return image.getPixel(24, 24).also { image.recycle() }
    }
    val prefs = Prefs(context)
    val previousPack = prefs.iconPackPackage
    val previousColorful = prefs.useColorfulIcons
    try {
        prefs.iconPackPackage = pack
        prefs.useColorfulIcons = true
        IconManager.clearCache()
        val user = Process.myUserHandle()
        val pkg = context.packageName
        val first = "app.olauncher.MainActivity"
        val second = "app.olauncher.SecondActivity"
        val icon = IconManager.getAppIcon(context, pkg, user, Color.WHITE, first)
        check(color(icon) == Color.RED)
        check(color(IconManager.getAppIcon(context, pkg, user, Color.WHITE, second)) == Color.BLUE) {
            "Different activities must not share a cached pack icon"
        }
        icon!!.setTint(Color.GREEN)
        check(color(IconManager.getAppIcon(context, pkg, user, Color.WHITE, first)) == Color.RED)
        prefs.useColorfulIcons = false
        check(color(IconManager.getAppIcon(context, pkg, user, Color.WHITE, first)) == Color.WHITE)
        check(InstalledIconPacks.icon(context, pack, "missing.app", null) == null)
        check(InstalledIconPacks.icon(context, "missing.pack", pkg, first) == null)
        prefs.iconPackPackage = "missing.pack"
        check(IconManager.getAppIcon(context, pkg, user, Color.WHITE, first) != null) {
            "An unavailable restored or removed pack must fall back to app icons"
        }
        val restored = Prefs(context)
        check(restored.iconPackPackage == "missing.pack")
    } finally {
        prefs.iconPackPackage = previousPack
        prefs.useColorfulIcons = previousColorful
        IconManager.clearCache()
    }
}
