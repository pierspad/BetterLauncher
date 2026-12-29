package app.olauncher

import android.app.Instrumentation
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.core.widget.NestedScrollView
import app.olauncher.helper.IconPackDialogs
import app.olauncher.helper.IconPackInstaller
import app.olauncher.helper.InstalledIconPacks
import java.util.Locale

fun runIconPackDialogRegression(instrumentation: Instrumentation) {
    val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext,
        SettingsLifecycleHostActivity::class.java)
        .putExtra(SettingsLifecycleHostActivity.REGRESSION_EXTRA, true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    fun main(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { runCatching(block).onFailure { failure = it } }
        failure?.let { throw it }
    }
    try {
        main {
            val uri = Uri.parse("content://documents/icon-pack.apk")
            val install = IconPackInstaller.installIntent(uri)
            check(install.action == Intent.ACTION_VIEW && install.data == uri)
            check(install.type == IconPackInstaller.APK_MIME)
            check(install.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            check(install.clipData!!.getItemAt(0).uri == uri)
            InstalledIconPacks.clearCache()
            val fastStart = android.os.SystemClock.elapsedRealtime()
            val fast = InstalledIconPacks.fastAvailable(activity)
            val fastElapsed = android.os.SystemClock.elapsedRealtime() - fastStart
            check(fastElapsed < 500) { "InstalledIconPacks.fastAvailable took too long: ${fastElapsed}ms" }
            check(fast.none { it.packageName == "${activity.packageName}.test" }) {
                "Test package must not appear in fast icon pack chooser"
            }
            val discovered = InstalledIconPacks.available(activity)
            check(discovered.none { it.packageName == "${activity.packageName}.test" }) {
                "Test package must not appear in icon pack chooser"
            }
            val cachedStart = android.os.SystemClock.elapsedRealtime()
            val cached = InstalledIconPacks.available(activity)
            val cachedElapsed = android.os.SystemClock.elapsedRealtime() - cachedStart
            check(cachedElapsed < 100) { "Cached InstalledIconPacks.available took too long: ${cachedElapsed}ms" }
            check(cached == discovered)
            val languages = listOf("en", "ar", "bn", "ca", "de", "es-ES", "es-US", "fr", "he", "hi", "hr", "hu",
                "id", "it", "ja", "ko", "nl", "pl", "pt-BR", "ru", "sv", "tr", "uk", "zh")
            val packs = (0 until 40).map { InstalledIconPacks.Pack("pack.$it", "Pack $it") }
            for (language in languages) for (scale in listOf(1f, 2f)) for (landscape in listOf(false, true)) {
                val config = Configuration(activity.resources.configuration).apply {
                    setLocale(Locale.forLanguageTag(language))
                    fontScale = scale
                    screenWidthDp = if (landscape) 640 else 320
                    screenHeightDp = if (landscape) 320 else 640
                    orientation = if (landscape) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
                }
                val context = ContextThemeWrapper(activity.createConfigurationContext(config), R.style.AppTheme)
                var selected: String? = null
                var installCount = 0
                var githubCount = 0
                var helpCount = 0
                val picker = IconPackDialogs.chooser(context, packs, "", { selected = it },
                    { githubCount++ }, { installCount++ }, { helpCount++ }).apply { create() }
                val help = IconPackDialogs.help(context) {}.apply { create() }
                try {
                    val width = (minOf(380, config.screenWidthDp - 32) * context.resources.displayMetrics.density).toInt()
                    val height = (minOf(560, config.screenHeightDp - 32) * context.resources.displayMetrics.density).toInt()
                    for ((dialog, rootId, scrollId, actions) in listOf(
                        Quad(picker, R.id.packSurface, R.id.packScroll, listOf(R.id.packGithub, R.id.packInstall)),
                        Quad(help, R.id.packHelpSurface, R.id.packHelpScroll, listOf(R.id.packHelpGithub, R.id.packHelpClose)),
                    )) {
                        check(dialog.window?.attributes?.gravity == android.view.Gravity.CENTER) {
                            "Dialog must be centered vertically"
                        }
                        val root = dialog.findViewById<ViewGroup>(rootId)!!
                        root.layoutDirection = config.layoutDirection
                        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                        root.layout(0, 0, width, height)
                        val scroll = root.findViewById<NestedScrollView>(scrollId)
                        check(scroll.height > 0) { "No list/body space: $language $scale landscape=$landscape" }
                        val tops = actions.map { id ->
                            val action = root.findViewById<TextView>(id)
                            val bounds = Rect()
                            action.getDrawingRect(bounds)
                            root.offsetDescendantRectToMyCoords(action, bounds)
                            check(bounds.top >= 0 && bounds.bottom <= height) {
                                "Footer clipped: $language $scale landscape=$landscape $bounds"
                            }
                            check(action.isClickable && action.layout.height <= action.height - action.compoundPaddingTop - action.compoundPaddingBottom)
                            if (id != R.id.packHelpClose) check(action.compoundDrawablesRelative[0] != null)
                            action.top
                        }
                        scroll.scrollTo(0, scroll.getChildAt(0).height)
                        check(actions.map { root.findViewById<View>(it).top } == tops) { "Footer must stay fixed" }
                        scroll.scrollTo(0, 0)
                        if (language in listOf("it", "ar", "de") && scale == 1f && !landscape) {
                            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            root.draw(Canvas(image))
                            java.io.File(activity.cacheDir, "pack-dialog-$rootId-$language.png").outputStream().use {
                                image.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                            image.recycle()
                        }
                    }
                    val options = picker.findViewById<android.widget.RadioGroup>(R.id.packOptions)!!
                    val defaultRow = options.getChildAt(0) as AppCompatRadioButton
                    check(defaultRow.isChecked)
                    check(defaultRow.text == context.getString(R.string.icon_pack_default))
                    check(defaultRow.compoundDrawablesRelative[0] != null) { "Lawnicons row must have a monochrome icon" }
                    options.getChildAt(1).performClick()
                    check(selected == "pack.0")
                    picker.findViewById<View>(R.id.packGithub)!!.performClick()
                    picker.findViewById<View>(R.id.packInstall)!!.performClick()
                    picker.findViewById<View>(R.id.packHelp)!!.performClick()
                    check(githubCount == 1 && installCount == 1 && helpCount == 1)
                } finally { picker.dismiss(); help.dismiss() }
            }
        }
    } finally { main { activity.finish() }; instrumentation.waitForIdleSync() }
}

private data class Quad(val dialog: android.app.Dialog, val root: Int, val scroll: Int, val actions: List<Int>)
