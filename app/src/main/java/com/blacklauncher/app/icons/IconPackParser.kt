package com.blacklauncher.app.icons

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import androidx.core.content.res.ResourcesCompat

data class InstalledIconPack(
    val packageName: String,
    val label: String
)

object IconPackParser {
    private val ITEM_TAG_REGEX = Regex("<item\\b([^>]*)/?>", RegexOption.IGNORE_CASE)
    private val COMPONENT_ATTR_REGEX = Regex("""component\s*=\s*["']ComponentInfo\{([^}]+)\}["']""")
    private val DRAWABLE_ATTR_REGEX = Regex("""drawable\s*=\s*["']([^"']+)["']""")

    /**
     * Parses standard ADW/Nova appfilter.xml into a map of "packageName/className" -> "drawable_name".
     * Pure Kotlin so it runs identically on Android and JVM unit tests.
     */
    fun parseAppFilterXml(xmlText: String): Map<String, String> {
        if (xmlText.isBlank()) return emptyMap()
        val cleaned = xmlText.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        val result = HashMap<String, String>(256)
        for (match in ITEM_TAG_REGEX.findAll(cleaned)) {
            val attrs = match.groupValues[1]
            val compMatch = COMPONENT_ATTR_REGEX.find(attrs) ?: continue
            val drawMatch = DRAWABLE_ATTR_REGEX.find(attrs) ?: continue
            val component = compMatch.groupValues[1].trim()
            val drawable = drawMatch.groupValues[1].trim()
            if (component.contains('/') && drawable.isNotEmpty()) {
                result[component] = drawable
            }
        }
        return result
    }
}

class IconPackManager(private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private var loadedPackage: String? = null
    private var loadedResources: Resources? = null
    private var loadedMap: Map<String, String> = emptyMap()

    fun discoverIconPacks(): List<InstalledIconPack> {
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.anddoes.launcher.THEME"
        )
        val seen = LinkedHashMap<String, InstalledIconPack>()
        for (action in actions) {
            val resolved = runCatching {
                pm.queryIntentActivities(Intent(action), PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrDefault(emptyList())
            for (info in resolved) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (!seen.containsKey(pkg)) {
                    val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                    seen[pkg] = InstalledIconPack(pkg, label)
                }
            }
        }
        return seen.values.sortedBy { it.label.lowercase() }
    }

    @Synchronized
    fun loadPack(packageName: String?) {
        if (packageName == null) {
            loadedPackage = null
            loadedResources = null
            loadedMap = emptyMap()
            return
        }
        if (packageName == loadedPackage && loadedResources != null) return

        val res = runCatching { pm.getResourcesForApplication(packageName) }.getOrNull()
        if (res == null) {
            loadedPackage = null
            loadedResources = null
            loadedMap = emptyMap()
            return
        }
        val xmlText = readAppFilter(res, packageName)
        loadedPackage = packageName
        loadedResources = res
        loadedMap = if (xmlText != null) IconPackParser.parseAppFilterXml(xmlText) else emptyMap()
    }

    fun loadIconForComponent(packageName: String, className: String): Drawable? {
        val res = loadedResources ?: return null
        val packPkg = loadedPackage ?: return null
        val drawableName = loadedMap["$packageName/$className"] ?: return null
        val id = res.getIdentifier(drawableName, "drawable", packPkg)
        if (id == 0) return null
        return runCatching { ResourcesCompat.getDrawable(res, id, null) }.getOrNull()
    }

    private fun readAppFilter(res: Resources, packPkg: String): String? {
        // 1. Try assets/appfilter.xml (most common in modern icon packs)
        runCatching {
            res.assets.open("appfilter.xml").bufferedReader(Charsets.UTF_8).use { return it.readText() }
        }
        // 2. Fallback to res/xml/appfilter.xml via XmlResourceParser
        val xmlId = res.getIdentifier("appfilter", "xml", packPkg)
        if (xmlId != 0) {
            return runCatching {
                val parser = res.getXml(xmlId)
                val sb = StringBuilder()
                var event = parser.eventType
                while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                    if (event == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "item") {
                        val comp = parser.getAttributeValue(null, "component")
                        val draw = parser.getAttributeValue(null, "drawable")
                        if (!comp.isNullOrEmpty() && !draw.isNullOrEmpty()) {
                            sb.append("<item component=\"").append(comp)
                                .append("\" drawable=\"").append(draw).append("\" />\n")
                        }
                    }
                    event = parser.next()
                }
                sb.toString()
            }.getOrNull()
        }
        return null
    }
}
