package com.blacklauncher.app.icons

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.LruCache
import com.blacklauncher.app.autotune.TuningConfig
import com.blacklauncher.app.model.AppEntry
import com.blacklauncher.app.model.IconShape
import com.blacklauncher.app.model.IconStyle
import com.blacklauncher.app.model.LauncherPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class IconCache(private val context: Context) {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val iconDispatcher = Dispatchers.IO.limitedParallelism(2)
    private val scope = CoroutineScope(SupervisorJob() + iconDispatcher)
    private val diskDir = File(context.cacheDir, "icons_v4").apply {
        mkdirs()
        File(context.cacheDir, "icons_v1").takeIf { it.exists() }?.deleteRecursively()
        File(context.cacheDir, "icons_v2").takeIf { it.exists() }?.deleteRecursively()
        File(context.cacheDir, "icons_v3").takeIf { it.exists() }?.deleteRecursively()
    }
    private val iconPackManager = IconPackManager(context)
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager

    @Volatile
    private var memoryCache: LruCache<String, Bitmap> = createMemoryCache(8)

    @Volatile
    private var currentCacheMb: Int = 8

    @Volatile
    private var currentScaleCapPx: Int = 112

    fun applyTuning(config: TuningConfig) {
        currentScaleCapPx = config.iconScaleCapPx
        if (config.iconCacheMb != currentCacheMb) {
            currentCacheMb = config.iconCacheMb
            memoryCache = createMemoryCache(config.iconCacheMb)
        }
    }

    fun getCachedImmediate(entry: AppEntry, prefs: LauncherPrefs, requestedPx: Int): Bitmap? {
        val targetPx = requestedPx.coerceAtMost(currentScaleCapPx).coerceAtLeast(48)
        val key = buildCacheKey(entry, prefs, targetPx)
        return memoryCache.get(key)
    }

    fun loadAsync(
        entry: AppEntry,
        prefs: LauncherPrefs,
        requestedPx: Int,
        onReady: (Bitmap?) -> Unit
    ) {
        val targetPx = requestedPx.coerceAtMost(currentScaleCapPx).coerceAtLeast(48)
        val key = buildCacheKey(entry, prefs, targetPx)
        memoryCache.get(key)?.let {
            onReady(it)
            return
        }

        scope.launch {
            val bmp = loadOrRenderBlocking(entry, prefs, targetPx, key)
            withContext(Dispatchers.Main) {
                onReady(bmp)
            }
        }
    }

    fun preloadInBackground(apps: List<AppEntry>, prefs: LauncherPrefs, requestedPx: Int, limit: Int = 36) {
        val targetPx = requestedPx.coerceAtMost(currentScaleCapPx).coerceAtLeast(48)
        scope.launch {
            if (prefs.iconStyle == IconStyle.ICON_PACK) {
                iconPackManager.loadPack(prefs.iconPackPackage)
            }
            for (app in apps.take(limit)) {
                val key = buildCacheKey(app, prefs, targetPx)
                if (memoryCache.get(key) == null) {
                    loadOrRenderBlocking(app, prefs, targetPx, key)
                }
            }
        }
    }

    fun clearAll() {
        memoryCache.evictAll()
        scope.launch {
            diskDir.listFiles()?.forEach { it.delete() }
        }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                memoryCache.evictAll()
            }
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                memoryCache.trimToSize((memoryCache.maxSize() * 3) / 4)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                memoryCache.trimToSize(memoryCache.maxSize() / 2)
            }
        }
    }

    fun discoverIconPacks(): List<InstalledIconPack> = iconPackManager.discoverIconPacks()

    fun currentMemoryUsageKb(): Int = memoryCache.size() / 1024

    private fun loadOrRenderBlocking(
        entry: AppEntry,
        prefs: LauncherPrefs,
        targetPx: Int,
        cacheKey: String
    ): Bitmap? {
        memoryCache.get(cacheKey)?.let { return it }

        val diskFile = File(diskDir, "${cacheKey.hashCode().toUInt()}.png")
        if (diskFile.exists() && diskFile.length() > 0L) {
            val decoded = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
            if (decoded != null) {
                memoryCache.put(cacheKey, decoded)
                return decoded
            }
        }

        val userHandle: UserHandle = userManager.getUserForSerialNumber(entry.key.userSerial)
            ?: Process.myUserHandle()

        val effectiveStyle = prefs.effectiveIconStyle
        val rawDrawable = loadRawDrawable(entry, prefs, userHandle) ?: return null
        val masked = runCatching {
            IconMasker.renderMaskedBitmap(
                context = context,
                rawDrawable = rawDrawable,
                userHandle = userHandle,
                sizePx = targetPx,
                shape = prefs.iconShape,
                style = effectiveStyle,
                cornerPercent = prefs.iconCornerPercent
            )
        }.getOrNull() ?: return null

        memoryCache.put(cacheKey, masked)
        runCatching {
            FileOutputStream(diskFile).use { fos ->
                masked.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
        }
        return masked
    }

    private fun loadRawDrawable(
        entry: AppEntry,
        prefs: LauncherPrefs,
        userHandle: UserHandle
    ): android.graphics.drawable.Drawable? {
        if (prefs.effectiveIconStyle == IconStyle.ICON_PACK && !prefs.iconPackPackage.isNullOrEmpty()) {
            iconPackManager.loadPack(prefs.iconPackPackage)
            iconPackManager.loadIconForComponent(entry.key.packageName, entry.key.className)?.let {
                return it
            }
        }
        val activities = runCatching {
            launcherApps.getActivityList(entry.key.packageName, userHandle)
        }.getOrDefault(emptyList())

        val matched = activities.firstOrNull { it.componentName.className == entry.key.className }
            ?: activities.firstOrNull()
        if (matched != null) {
            return runCatching { matched.getIcon(0) }.getOrNull()
        }
        return runCatching {
            context.packageManager.getActivityIcon(entry.key.toComponentName())
        }.getOrElse {
            runCatching { context.packageManager.getApplicationIcon(entry.key.packageName) }.getOrNull()
        }
    }

    internal fun buildCacheKey(entry: AppEntry, prefs: LauncherPrefs, px: Int): String {
        val style = prefs.effectiveIconStyle
        val pack = if (style == IconStyle.ICON_PACK) prefs.iconPackPackage.orEmpty() else ""
        return "${entry.key.flatten()}|${entry.versionCode}|${prefs.iconShape.ordinal}|${prefs.iconCornerPercent}|${style.ordinal}|$pack|$px"
    }

    private fun createMemoryCache(maxMb: Int): LruCache<String, Bitmap> {
        val maxBytes = (maxMb.coerceIn(4, 48)) * 1024 * 1024
        return object : LruCache<String, Bitmap>(maxBytes) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
        }
    }
}
