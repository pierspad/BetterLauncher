package app.olauncher.helper

import android.annotation.SuppressLint
import androidx.core.content.res.ResourcesCompat
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.zip.ZipFile

/** Reads installed APK resources; never executes a pack or loads its code. */
@SuppressLint("DiscouragedApi") // External icon packs publish names, not compile-time resource IDs.
internal object InstalledIconPacks {
    data class Pack(val packageName: String, val label: String)
    private data class Loaded(val packageName: String, val resources: Resources, val index: LawniconIndex)
    private val lock = Any()
    private var generation = 0L
    private var loaded: Loaded? = null
    private var cachedAvailable: List<Pack>? = null

    fun hasCachedAvailable(): Boolean = synchronized(lock) { cachedAvailable != null }

    private fun themeIntentPackages(pm: PackageManager): LinkedHashSet<String> {
        val packages = linkedSetOf<String>()
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.gau.go.launcherex.theme",
            "com.novalauncher.THEME",
            "com.anddoes.launcher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.fede.launcher.THEME_ICONPACK",
        )
        for (action in actions) {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(Intent(action), 0).forEach { packages += it.activityInfo.packageName }
        }
        return packages
    }

    private fun toSortedPacks(pm: PackageManager, packages: Collection<String>): List<Pack> =
        packages.mapNotNull { name -> runCatching {
            @Suppress("DEPRECATION")
            val info = pm.getApplicationInfo(name, 0)
            Pack(name, pm.getApplicationLabel(info).toString())
        }.getOrNull() }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })

    fun fastAvailable(context: Context, includeTestPackage: Boolean = false): List<Pack> {
        synchronized(lock) { if (!includeTestPackage) cachedAvailable?.let { return it } }
        val pm = context.packageManager
        val packages = themeIntentPackages(pm)
        if (!includeTestPackage) packages.remove("${context.packageName}.test")
        return toSortedPacks(pm, packages)
    }

    fun available(context: Context, includeTestPackage: Boolean = false): List<Pack> {
        val currentGeneration = synchronized(lock) {
            if (!includeTestPackage) cachedAvailable?.let { return it }
            generation
        }
        val pm = context.packageManager
        val packages = themeIntentPackages(pm)
        val testPackage = "${context.packageName}.test"
        // Some generated packs expose only appfilter.xml and no theme activity.
        @Suppress("DEPRECATION")
        val candidates = pm.getInstalledApplications(0).filter { app ->
            if (app.packageName == context.packageName || app.packageName in packages) return@filter false
            if (!includeTestPackage && app.packageName == testPackage) return@filter false
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            !isSystem && app.sourceDir != null
        }
        if (candidates.isNotEmpty()) {
            val pool = Executors.newFixedThreadPool(4)
            try {
                val tasks = candidates.map { app ->
                    Callable {
                        val found = runCatching {
                            ZipFile(app.sourceDir).use { zip ->
                                zip.getEntry("assets/appfilter.xml") != null ||
                                    zip.getEntry("res/xml/appfilter.xml") != null
                            }
                        }.getOrDefault(false)
                        if (found) app.packageName else null
                    }
                }
                for (future in pool.invokeAll(tasks)) {
                    runCatching { future.get() }.getOrNull()?.let { packages += it }
                }
            } finally {
                pool.shutdown()
            }
        }
        if (!includeTestPackage) packages.remove(testPackage)
        val result = toSortedPacks(pm, packages)
        if (!includeTestPackage) {
            synchronized(lock) { if (generation == currentGeneration) cachedAvailable = result }
        }
        return result
    }

    internal fun readIndex(parser: XmlPullParser): LawniconIndex {
        val mappings = linkedMapOf<String, String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                    val normalized = component.removePrefix("ComponentInfo{").removeSuffix("}")
                    val pkg = normalized.substringBefore('/')
                    var activity = normalized.substringAfter('/', "")
                    if (activity.startsWith('.')) activity = pkg + activity
                    if (pkg.isNotBlank() && activity.isNotBlank()) mappings["$pkg/$activity"] = drawable
                }
            }
            event = parser.next()
        }
        return LawniconIndex(mappings)
    }

    private fun load(context: Context, packageName: String): Loaded? {
        val currentGeneration = synchronized(lock) {
            loaded?.takeIf { it.packageName == packageName }?.let { return it }
            generation
        }
        val result = runCatching {
            val resources = context.packageManager.getResourcesForApplication(packageName)
            val xmlId = resources.getIdentifier("appfilter", "xml", packageName)
            val index = if (xmlId != 0) resources.getXml(xmlId).use(::readIndex) else {
                resources.assets.open("appfilter.xml").use { input ->
                    val parser = Xml.newPullParser()
                    parser.setInput(input, null)
                    readIndex(parser)
                }
            }
            Loaded(packageName, resources, index)
        }.getOrNull() ?: return null
        synchronized(lock) { if (generation == currentGeneration) loaded = result }
        return result
    }

    fun icon(context: Context, pack: String, appPackage: String, activity: String?): Drawable? = runCatching {
        val source = load(context, pack) ?: return null
        val name = source.index.drawableFor(appPackage, activity) ?: return null
        val id = source.resources.getIdentifier(name, "drawable", pack)
        if (id == 0) null else ResourcesCompat.getDrawable(source.resources, id, null)?.mutate()
    }.getOrNull()

    fun clearCache() = synchronized(lock) { generation++; loaded = null; cachedAvailable = null }
}
