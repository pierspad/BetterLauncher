package app.olauncher.helper

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.UserHandle
import android.util.Xml
import android.util.LruCache
import androidx.lifecycle.MutableLiveData
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import app.olauncher.R
import app.olauncher.data.AppModel
import app.olauncher.data.Prefs
import com.caverock.androidsvg.SVG
import org.xmlpull.v1.XmlPullParser

object IconManager {
    @Volatile
    private var appFilterIndex: LawniconIndex? = null

    @Volatile
    private var initialized = false
    private val initLock = Any()
    private var initializing = false
    val ready = MutableLiveData(false)

    private val cacheLock = Any()
    @Volatile
    private var cacheGeneration = 0L

    private val grayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    private data class CachedIcon(
        val state: Drawable.ConstantState,
        val bytes: Int,
        val grayscale: Boolean,
    )
    private val iconCache = object : LruCache<String, CachedIcon>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: CachedIcon) = value.bytes
    }

    private fun cached(context: Context, key: String): Drawable? =
        iconCache.get(key)?.let { icon ->
            icon.state.newDrawable(context.resources).mutate().withGrayscale(icon.grayscale)
        }

    private fun Drawable.withGrayscale(enabled: Boolean): Drawable = apply {
        if (enabled) mutate().colorFilter = grayscaleFilter
    }

    private fun cache(key: String, drawable: Drawable, generation: Long, grayscale: Boolean = false) {
        val state = drawable.constantState?.newDrawable()?.mutate()?.constantState ?: return
        val bytes = (drawable as? BitmapDrawable)?.bitmap?.allocationByteCount ?: 32 * 1024
        synchronized(cacheLock) {
            if (generation == cacheGeneration) iconCache.put(key, CachedIcon(state, bytes, grayscale))
        }
    }

    val hasLawnicons: Boolean
        get() = true

    fun init(context: Context) {
        if (initialized) return
        synchronized(initLock) {
            if (initialized || initializing) return
            initializing = true
            val appContext = context.applicationContext
            Thread {
                try {
                    loadAppFilter(appContext)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                initialized = true
                ready.postValue(true)
            }.start()
        }
    }

    private fun loadAppFilter(context: Context) {
        val map = mutableMapOf<String, String>()
        try {
            context.assets.open("lawnicons/appfilter.xml").use { inputStream ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(inputStream, null)
                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    if (eventType == XmlPullParser.START_TAG && parser.name == "item") {
                        val component = parser.getAttributeValue(null, "component")
                        val drawable = parser.getAttributeValue(null, "drawable")
                        if (component != null && drawable != null) {
                            val cleanComponent = component.substringAfter("{").substringBefore("}")
                            map[cleanComponent] = drawable
                        }
                    }
                    eventType = parser.next()
                }
            }
            appFilterIndex = LawniconIndex(map)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun useColorfulIcons(context: Context): Boolean =
        context.getSharedPreferences("com.pierspad.betterlauncher", Context.MODE_PRIVATE)
            .getBoolean("USE_COLORFUL_ICONS", false)

    private const val DEFAULT_LAWNICON_SIZE = 192f

    internal fun renderLawniconBitmap(svg: SVG, sizePx: Int): Bitmap {
        val size = sizePx.coerceAtLeast(1)
        if (svg.documentViewBox == null) {
            val docWidth = svg.documentWidth.takeIf { it > 0f } ?: DEFAULT_LAWNICON_SIZE
            val docHeight = svg.documentHeight.takeIf { it > 0f } ?: DEFAULT_LAWNICON_SIZE
            svg.setDocumentViewBox(0f, 0f, docWidth, docHeight)
        }
        svg.setDocumentWidth(size.toFloat())
        svg.setDocumentHeight(size.toFloat())
        val bitmap = createBitmap(size, size)
        svg.renderToCanvas(Canvas(bitmap))
        return bitmap
    }

    private fun getLawnicon(context: Context, packageName: String, activityClassName: String? = null): Drawable? {
        val index = appFilterIndex ?: return null
        if (index.drawableFor(packageName, null) == null) return null
        val activityName = activityClassName?.takeIf { it.isNotBlank() }
            ?: context.packageManager.getLaunchIntentForPackage(packageName)?.component?.className
        val drawableName = index.drawableFor(packageName, activityName)

        if (drawableName != null) {
            try {
                val svgAssetPath = "lawnicons/svgs/$drawableName.svg"
                context.assets.open(svgAssetPath).use { inputStream ->
                    val svg = SVG.getFromInputStream(inputStream)
                    val size = (48 * context.resources.displayMetrics.density).toInt()
                    return renderLawniconBitmap(svg, size).toDrawable(context.resources)
                }
            } catch (e: Exception) {
                // SVG not found or fails to load/parse
            }
        }
        return null
    }

    private fun appCacheKey(packageName: String, user: UserHandle, tint: Int?, colorful: Boolean, activity: String?, pack: String) =
        "$packageName|$user|$tint|$colorful|$initialized|$activity|$pack"

    private fun shortcutCacheKey(packageName: String, shortcutId: String, user: UserHandle) =
        "$packageName|shortcut|$shortcutId|$user"

    internal fun cachedModelIcon(context: Context, model: AppModel, tint: Int, colorful: Boolean): Drawable? {
        return when (model) {
            is AppModel.App -> cached(context, appCacheKey(model.appPackage, model.user, tint, colorful, model.activityClassName, Prefs(context).iconPackPackage))
            is AppModel.PinnedShortcut -> cached(context, shortcutCacheKey(model.appPackage, model.shortcutId, model.user))
                ?.withGrayscale(!colorful)
            else -> null
        }
    }

    fun getAppIcon(
        context: Context,
        packageName: String,
        userHandle: UserHandle,
        tintColor: Int? = null,
        activityClassName: String? = null,
    ): Drawable? {
        init(context)
        val colorful = useColorfulIcons(context)
        val generation = cacheGeneration
        val pack = Prefs(context).iconPackPackage
        val cacheKey = appCacheKey(packageName, userHandle, tintColor, colorful, activityClassName, pack)
        cached(context, cacheKey)?.let { return it }

        if (pack.isNotBlank()) {
            val activity = activityClassName?.takeIf { it.isNotBlank() }
                ?: context.packageManager.getLaunchIntentForPackage(packageName)?.component?.className
            InstalledIconPacks.icon(context, pack, packageName, activity)?.let { icon ->
                if (!colorful && tintColor != null) icon.setTint(tintColor)
                cache(cacheKey, icon, generation)
                return icon
            }
        }

        if (!colorful) {
            val lawnicon = getLawnicon(context, packageName, activityClassName)
            if (lawnicon != null) {
                if (tintColor != null) lawnicon.mutate().setTint(tintColor)
                cache(cacheKey, lawnicon, generation)
                return lawnicon
            }
        }

        // Keep the fallback monochrome even when the Lawnicons index is still loading.
        val drawable = try {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            val activity = launcherApps.getActivityList(packageName, userHandle).firstOrNull()
            activity?.getIcon(0) ?: context.packageManager.getApplicationIcon(packageName)
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
        cache(cacheKey, drawable, generation, grayscale = !colorful)
        return drawable.mutate().withGrayscale(!colorful)
    }

    fun getShortcutIcon(context: Context, packageName: String, shortcutId: String, userHandle: UserHandle): Drawable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val generation = cacheGeneration
        val cacheKey = shortcutCacheKey(packageName, shortcutId, userHandle)
        val grayscale = !useColorfulIcons(context)
        cached(context, cacheKey)?.let { return it.withGrayscale(grayscale) }

        var drawable: Drawable? = null
        try {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(packageName)
                setShortcutIds(listOf(shortcutId))
                setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
            }
            val shortcuts = launcherApps.getShortcuts(query, userHandle)
            val shortcutInfo = shortcuts?.firstOrNull()
            if (shortcutInfo != null) {
                drawable = launcherApps.getShortcutIconDrawable(shortcutInfo, context.resources.displayMetrics.densityDpi)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (drawable != null) {
            cache(cacheKey, drawable, generation)
        }
        return drawable?.mutate()?.withGrayscale(grayscale)
    }

    fun getModelIcon(context: Context, appModel: AppModel, tintColor: Int): Drawable? {
        return when (appModel) {
            is AppModel.App -> {
                getAppIcon(context, appModel.appPackage, appModel.user, tintColor, appModel.activityClassName)
            }
            is AppModel.PinnedShortcut -> {
                var icon = getShortcutIcon(context, appModel.appPackage, appModel.shortcutId, appModel.user)
                if (icon == null) {
                    icon = getAppIcon(context, appModel.appPackage, appModel.user, tintColor)
                }
                icon
            }
            is AppModel.SettingTile -> {
                val icon = ContextCompat.getDrawable(context, R.drawable.ic_sc_settings)
                icon?.mutate()?.apply { setTint(tintColor) }
            }
            is AppModel.Contact -> {
                val icon = ContextCompat.getDrawable(context, R.drawable.ic_sc_person)
                icon?.mutate()?.apply { setTint(tintColor) }
            }
            is AppModel.FolderHeader -> {
                val icon = ContextCompat.getDrawable(context, R.drawable.ic_sc_folder)
                icon?.mutate()?.apply { setTint(tintColor) }
            }
            else -> null
        }
    }

    /** Invalidates every tint/style and pinned shortcut cached for this package/profile. */
    fun invalidatePackage(packageName: String, userHandle: UserHandle) = synchronized(cacheLock) {
        cacheGeneration++
        val appPrefix = "$packageName|$userHandle|"
        val shortcutPrefix = "$packageName|shortcut|"
        val shortcutSuffix = "|$userHandle"
        for (key in iconCache.snapshot().keys) {
            if (key.startsWith(appPrefix) ||
                (key.startsWith(shortcutPrefix) && key.endsWith(shortcutSuffix))) {
                iconCache.remove(key)
            }
        }
    }

    fun clearCache() = synchronized(cacheLock) {
        cacheGeneration++
        InstalledIconPacks.clearCache()
        iconCache.evictAll()
    }
}
