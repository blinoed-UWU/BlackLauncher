package com.blacklauncher.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.blacklauncher.app.model.AppFocusBucket
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.neural.ExtensionKind
import com.blacklauncher.app.neural.NeuralExtension
import com.blacklauncher.app.util.GridCollisionHelper
import java.util.Locale

class LauncherDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE home_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                item_type TEXT NOT NULL,
                page INTEGER NOT NULL,
                cell_x INTEGER NOT NULL,
                cell_y INTEGER NOT NULL,
                span_x INTEGER NOT NULL DEFAULT 1,
                span_y INTEGER NOT NULL DEFAULT 1,
                is_dock INTEGER NOT NULL DEFAULT 0,
                is_focus_slot INTEGER NOT NULL DEFAULT 0,
                component_key TEXT,
                title TEXT,
                app_widget_id INTEGER NOT NULL DEFAULT -1,
                widget_provider TEXT,
                shortcut_id TEXT,
                is_cover INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE folder_members (
                folder_id INTEGER NOT NULL,
                position INTEGER NOT NULL,
                component_key TEXT NOT NULL,
                PRIMARY KEY (folder_id, position)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE app_overrides (
                component_key TEXT PRIMARY KEY,
                custom_label TEXT,
                is_hidden INTEGER NOT NULL DEFAULT 0,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                favorite_rank INTEGER NOT NULL DEFAULT 0,
                launch_count INTEGER NOT NULL DEFAULT 0,
                last_launch_ms INTEGER NOT NULL DEFAULT 0,
                focus_profile TEXT NOT NULL DEFAULT 'ANY'
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_home_items_page ON home_items(page, is_dock)")
        createNeuralExtensionsTable(db)
        createAppTagsTable(db)
    }

    private fun createAppTagsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS app_tags (
                package_name TEXT NOT NULL,
                class_name TEXT NOT NULL,
                tag TEXT NOT NULL,
                PRIMARY KEY (package_name, class_name, tag)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_app_tags_tag ON app_tags(tag)")
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean {
        return runCatching {
            db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    if (nameIdx >= 0 && c.getString(nameIdx).equals(column, ignoreCase = true)) {
                        return@use true
                    }
                }
                false
            }
        }.getOrDefault(false)
    }

    private fun createNeuralExtensionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS neural_extensions (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                subtitle TEXT NOT NULL,
                kind TEXT NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 1,
                pinned_focus INTEGER NOT NULL DEFAULT 0,
                accent_hex TEXT,
                config_json TEXT NOT NULL,
                state_json TEXT NOT NULL DEFAULT '{}',
                created_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            if (!hasColumn(db, "home_items", "shortcut_id")) {
                runCatching { db.execSQL("ALTER TABLE home_items ADD COLUMN shortcut_id TEXT") }
            }
        }
        if (oldVersion < 3) {
            runCatching { createNeuralExtensionsTable(db) }
        }
        if (oldVersion < 4) {
            if (!hasColumn(db, "home_items", "is_cover")) {
                runCatching {
                    db.execSQL("ALTER TABLE home_items ADD COLUMN is_cover INTEGER NOT NULL DEFAULT 0")
                }
            }
            runCatching { createAppTagsTable(db) }
        }
        if (oldVersion < 5) {
            if (!hasColumn(db, "app_overrides", "focus_profile")) {
                runCatching {
                    db.execSQL("ALTER TABLE app_overrides ADD COLUMN focus_profile TEXT NOT NULL DEFAULT 'ANY'")
                }
            }
        }
    }

    fun loadAllOverrides(): Map<ComponentKey, AppOverrideRecord> {
        val result = HashMap<ComponentKey, AppOverrideRecord>()
        readableDatabase.rawQuery(
            """
            SELECT component_key, custom_label, is_hidden, is_favorite,
                   favorite_rank, launch_count, last_launch_ms, focus_profile
            FROM app_overrides
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val key = ComponentKey.parse(c.getString(0)) ?: continue
                result[key] = AppOverrideRecord(
                    key = key,
                    customLabel = c.getString(1),
                    isHidden = c.getInt(2) != 0,
                    isFavorite = c.getInt(3) != 0,
                    favoriteRank = c.getInt(4),
                    launchCount = c.getInt(5),
                    lastLaunchMs = c.getLong(6),
                    focusProfile = AppFocusBucket.fromRaw(c.getString(7))
                )
            }
        }
        return result
    }

    fun upsertOverride(record: AppOverrideRecord) {
        val cv = ContentValues().apply {
            put("component_key", record.key.flatten())
            put("custom_label", record.customLabel)
            put("is_hidden", if (record.isHidden) 1 else 0)
            put("is_favorite", if (record.isFavorite) 1 else 0)
            put("favorite_rank", record.favoriteRank)
            put("launch_count", record.launchCount)
            put("last_launch_ms", record.lastLaunchMs)
            put("focus_profile", record.focusProfile.name)
        }
        writableDatabase.insertWithOnConflict("app_overrides", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /**
     * Single-row primary-key launch counter increment without scanning `app_overrides`
     * or clobbering `custom_label`, `is_hidden`, `is_favorite`, `favorite_rank`, or `focus_profile`.
     * Uses `CONFLICT_IGNORE` + `UPDATE` for 100% SQLite 3.18+ compatibility (Android 8.0 API 26+).
     */
    fun incrementLaunchCount(key: ComponentKey, nowMs: Long = System.currentTimeMillis()) {
        val flatKey = key.flatten()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val seedCv = ContentValues().apply {
                put("component_key", flatKey)
                putNull("custom_label")
                put("is_hidden", 0)
                put("is_favorite", 0)
                put("favorite_rank", 0)
                put("launch_count", 0)
                put("last_launch_ms", 0L)
                put("focus_profile", AppFocusBucket.ANY.name)
            }
            db.insertWithOnConflict("app_overrides", null, seedCv, SQLiteDatabase.CONFLICT_IGNORE)
            db.execSQL(
                "UPDATE app_overrides SET launch_count = launch_count + 1, last_launch_ms = ? WHERE component_key = ?",
                arrayOf<Any>(nowMs, flatKey)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadAllHomeItems(): List<HomeItem> {
        val folderMembers = HashMap<Long, MutableList<ComponentKey>>()
        readableDatabase.rawQuery(
            "SELECT folder_id, component_key FROM folder_members ORDER BY folder_id, position ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val fid = c.getLong(0)
                val key = ComponentKey.parse(c.getString(1)) ?: continue
                folderMembers.getOrPut(fid) { ArrayList() }.add(key)
            }
        }

        val items = ArrayList<HomeItem>()
        readableDatabase.rawQuery(
            """
            SELECT id, item_type, page, cell_x, cell_y, span_x, span_y,
                   is_dock, is_focus_slot, component_key, title, app_widget_id, widget_provider, shortcut_id, is_cover
            FROM home_items
            ORDER BY is_dock DESC, page ASC, cell_y ASC, cell_x ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val type = c.getString(1)
                val page = c.getInt(2)
                val cellX = c.getInt(3)
                val cellY = c.getInt(4)
                val spanX = c.getInt(5)
                val spanY = c.getInt(6)
                val isDock = c.getInt(7) != 0
                val isFocusSlot = c.getInt(8) != 0
                val compKeyStr = c.getString(9)
                val title = c.getString(10)
                val widgetId = c.getInt(11)
                val provider = c.getString(12)
                val shortcutId = c.getString(13)
                val isCover = c.getInt(14) != 0

                when (type) {
                    "APP" -> {
                        val key = compKeyStr?.let { ComponentKey.parse(it) } ?: continue
                        val sx = if (isDock) 1 else spanX.coerceIn(1, GridCollisionHelper.MAX_BENTO_SPAN_X)
                        val sy = if (isDock) 1 else spanY.coerceIn(1, GridCollisionHelper.MAX_BENTO_SPAN_Y)
                        items.add(
                            HomeItem.AppShortcut(
                                id = id,
                                page = page,
                                cellX = cellX,
                                cellY = cellY,
                                isDock = isDock,
                                key = key,
                                customTitle = title,
                                spanX = sx,
                                spanY = sy
                            )
                        )
                    }
                    "SHORTCUT" -> {
                        if (!compKeyStr.isNullOrEmpty() && !shortcutId.isNullOrEmpty()) {
                            items.add(
                                HomeItem.PinnedShortcut(
                                    id = id,
                                    page = page,
                                    cellX = cellX,
                                    cellY = cellY,
                                    isDock = isDock,
                                    packageName = compKeyStr,
                                    shortcutId = shortcutId,
                                    label = title?.takeIf { it.isNotBlank() } ?: "Ярлык"
                                )
                            )
                        }
                    }
                    "FOLDER" -> {
                        val members = folderMembers[id].orEmpty()
                        val sx = if (isDock) 1 else spanX.coerceIn(1, GridCollisionHelper.MAX_BENTO_SPAN_X)
                        val sy = if (isDock) 1 else spanY.coerceIn(1, GridCollisionHelper.MAX_BENTO_SPAN_Y)
                        items.add(
                            HomeItem.Folder(
                                id = id,
                                page = page,
                                cellX = cellX,
                                cellY = cellY,
                                isDock = isDock,
                                title = title?.takeIf { it.isNotBlank() } ?: "Папка",
                                members = members,
                                isCoverFolder = isCover,
                                spanX = sx,
                                spanY = sy
                            )
                        )
                    }
                    "WIDGET" -> {
                        if (!provider.isNullOrEmpty()) {
                            items.add(
                                HomeItem.Widget(
                                    id = id,
                                    page = page,
                                    cellX = cellX,
                                    cellY = cellY,
                                    spanX = spanX.coerceAtLeast(1),
                                    spanY = spanY.coerceAtLeast(1),
                                    appWidgetId = widgetId,
                                    provider = provider,
                                    isFocusSlot = isFocusSlot
                                )
                            )
                        }
                    }
                    "NEURAL_WIDGET" -> {
                        if (!compKeyStr.isNullOrEmpty()) {
                            items.add(
                                HomeItem.NeuralWidget(
                                    id = id,
                                    page = page,
                                    cellX = cellX,
                                    cellY = cellY,
                                    spanX = spanX.coerceAtLeast(1),
                                    spanY = spanY.coerceAtLeast(1),
                                    extensionId = compKeyStr
                                )
                            )
                        }
                    }
                }
            }
        }
        return items
    }

    fun insertHomeItem(item: HomeItem): Long {
        val db = writableDatabase
        val cv = contentValuesFor(item)
        val newId = db.insert("home_items", null, cv)
        if (item is HomeItem.Folder && newId > 0) {
            replaceFolderMembers(db, newId, item.members)
        }
        return newId
    }

    fun updateHomeItem(item: HomeItem) {
        val db = writableDatabase
        val cv = contentValuesFor(item)
        db.update("home_items", cv, "id = ?", arrayOf(item.id.toString()))
        if (item is HomeItem.Folder) {
            replaceFolderMembers(db, item.id, item.members)
        }
    }

    fun deleteHomeItem(id: Long) {
        val db = writableDatabase
        db.delete("folder_members", "folder_id = ?", arrayOf(id.toString()))
        db.delete("home_items", "id = ?", arrayOf(id.toString()))
    }

    fun setFolderCoverMode(folderId: Long, isCover: Boolean) {
        val cv = ContentValues().apply {
            put("is_cover", if (isCover) 1 else 0)
        }
        writableDatabase.update(
            "home_items",
            cv,
            "id = ? AND item_type = 'FOLDER'",
            arrayOf(folderId.toString())
        )
    }

    fun loadAllTags(): Map<String, Set<String>> {
        val map = LinkedHashMap<String, LinkedHashSet<String>>()
        readableDatabase.rawQuery(
            "SELECT package_name, class_name, tag FROM app_tags ORDER BY package_name ASC, class_name ASC, tag ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val pkg = c.getString(0) ?: continue
                val cls = c.getString(1) ?: continue
                val tag = c.getString(2) ?: continue
                map.getOrPut("$pkg/$cls") { LinkedHashSet() }.add(tag)
            }
        }
        return map
    }

    fun getAllUniqueTags(): List<String> {
        val tags = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT tag FROM app_tags ORDER BY tag ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                c.getString(0)?.takeIf { it.isNotEmpty() }?.let { tags.add(it) }
            }
        }
        return tags
    }

    fun getTagsForApp(packageName: String, className: String): Set<String> {
        val tags = LinkedHashSet<String>()
        readableDatabase.rawQuery(
            "SELECT tag FROM app_tags WHERE package_name = ? AND class_name = ? ORDER BY tag ASC",
            arrayOf(packageName, className)
        ).use { c ->
            while (c.moveToNext()) {
                c.getString(0)?.takeIf { it.isNotEmpty() }?.let { tags.add(it) }
            }
        }
        return tags
    }

    fun addTag(packageName: String, className: String, rawTag: String): Boolean {
        val norm = normalizeTag(rawTag) ?: return false
        val cv = ContentValues().apply {
            put("package_name", packageName)
            put("class_name", className)
            put("tag", norm)
        }
        writableDatabase.insertWithOnConflict("app_tags", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        return true
    }

    fun removeTag(packageName: String, className: String, rawTag: String) {
        val norm = normalizeTag(rawTag) ?: return
        writableDatabase.delete(
            "app_tags",
            "package_name = ? AND class_name = ? AND tag = ?",
            arrayOf(packageName, className, norm)
        )
    }

    fun setTagsForApp(packageName: String, className: String, rawTags: Collection<String>) {
        val normalized = rawTags.mapNotNull { normalizeTag(it) }.distinct().sorted()
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                "app_tags",
                "package_name = ? AND class_name = ?",
                arrayOf(packageName, className)
            )
            for (tag in normalized) {
                val cv = ContentValues().apply {
                    put("package_name", packageName)
                    put("class_name", className)
                    put("tag", tag)
                }
                db.insertWithOnConflict("app_tags", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadAllNeuralExtensions(): List<NeuralExtension> {
        val list = ArrayList<NeuralExtension>()
        readableDatabase.rawQuery(
            """
            SELECT id, title, subtitle, kind, enabled, pinned_focus, accent_hex, config_json, state_json, created_at_ms
            FROM neural_extensions
            ORDER BY created_at_ms DESC, title ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val kind = runCatching { ExtensionKind.valueOf(c.getString(3)) }.getOrNull() ?: continue
                list.add(
                    NeuralExtension(
                        id = c.getString(0),
                        title = c.getString(1),
                        subtitle = c.getString(2),
                        kind = kind,
                        enabled = c.getInt(4) != 0,
                        pinnedToFocus = c.getInt(5) != 0,
                        accentHex = c.getString(6),
                        configJson = c.getString(7),
                        stateJson = c.getString(8) ?: "{}",
                        createdAtMs = c.getLong(9)
                    )
                )
            }
        }
        return list
    }

    fun upsertNeuralExtension(ext: NeuralExtension) {
        val cv = ContentValues().apply {
            put("id", ext.id)
            put("title", ext.title)
            put("subtitle", ext.subtitle)
            put("kind", ext.kind.name)
            put("enabled", if (ext.enabled) 1 else 0)
            put("pinned_focus", if (ext.pinnedToFocus) 1 else 0)
            put("accent_hex", ext.accentHex)
            put("config_json", ext.configJson)
            put("state_json", ext.stateJson)
            put("created_at_ms", ext.createdAtMs)
        }
        writableDatabase.insertWithOnConflict("neural_extensions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteNeuralExtension(id: String) {
        val db = writableDatabase
        db.delete("neural_extensions", "id = ?", arrayOf(id))
        db.delete("home_items", "item_type = 'NEURAL_WIDGET' AND component_key = ?", arrayOf(id))
    }

    fun replaceAllFromBackup(
        overrides: List<AppOverrideRecord>,
        items: List<HomeItem>,
        neuralExtensions: List<NeuralExtension> = emptyList(),
        appTags: Map<String, Set<String>> = emptyMap(),
        replaceAppTags: Boolean = appTags.isNotEmpty()
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("folder_members", null, null)
            db.delete("home_items", null, null)
            db.delete("app_overrides", null, null)
            if (neuralExtensions.isNotEmpty()) {
                db.delete("neural_extensions", null, null)
            }
            if (replaceAppTags) {
                db.delete("app_tags", null, null)
            }

            for (o in overrides) {
                val cv = ContentValues().apply {
                    put("component_key", o.key.flatten())
                    put("custom_label", o.customLabel)
                    put("is_hidden", if (o.isHidden) 1 else 0)
                    put("is_favorite", if (o.isFavorite) 1 else 0)
                    put("favorite_rank", o.favoriteRank)
                    put("launch_count", o.launchCount)
                    put("last_launch_ms", o.lastLaunchMs)
                    put("focus_profile", o.focusProfile.name)
                }
                db.insert("app_overrides", null, cv)
            }

            for (item in items) {
                val newId = db.insert("home_items", null, contentValuesFor(item))
                if (item is HomeItem.Folder && newId > 0) {
                    replaceFolderMembers(db, newId, item.members)
                }
            }

            for (ext in neuralExtensions) {
                val cv = ContentValues().apply {
                    put("id", ext.id)
                    put("title", ext.title)
                    put("subtitle", ext.subtitle)
                    put("kind", ext.kind.name)
                    put("enabled", if (ext.enabled) 1 else 0)
                    put("pinned_focus", if (ext.pinnedToFocus) 1 else 0)
                    put("accent_hex", ext.accentHex)
                    put("config_json", ext.configJson)
                    put("state_json", ext.stateJson)
                    put("created_at_ms", ext.createdAtMs)
                }
                db.insertWithOnConflict("neural_extensions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            if (replaceAppTags) {
                for ((rawKey, tags) in appTags) {
                    val parsed = ComponentKey.parse(rawKey) ?: continue
                    for (rawTag in tags) {
                        val norm = normalizeTag(rawTag) ?: continue
                        val cv = ContentValues().apply {
                            put("package_name", parsed.packageName)
                            put("class_name", parsed.className)
                            put("tag", norm)
                        }
                        db.insertWithOnConflict("app_tags", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun contentValuesFor(item: HomeItem): ContentValues = ContentValues().apply {
        when (item) {
            is HomeItem.AppShortcut -> {
                val sx = if (item.isDock) 1 else item.spanX.coerceIn(1, GridCollisionHelper.MAX_BENTO_SPAN_X)
                val sy = if (item.isDock) 1 else item.spanY.coerceIn(1, GridCollisionHelper.MAX_BENTO_SPAN_Y)
                put("item_type", "APP")
                put("page", item.page)
                put("cell_x", item.cellX)
                put("cell_y", item.cellY)
                put("span_x", sx)
                put("span_y", sy)
                put("is_dock", if (item.isDock) 1 else 0)
                put("is_focus_slot", 0)
                put("component_key", item.key.flatten())
                put("title", item.customTitle)
                put("app_widget_id", -1)
                putNull("widget_provider")
                putNull("shortcut_id")
                put("is_cover", 0)
            }
            is HomeItem.PinnedShortcut -> {
                put("item_type", "SHORTCUT")
                put("page", item.page)
                put("cell_x", item.cellX)
                put("cell_y", item.cellY)
                put("span_x", 1)
                put("span_y", 1)
                put("is_dock", if (item.isDock) 1 else 0)
                put("is_focus_slot", 0)
                put("component_key", item.packageName)
                put("title", item.label)
                put("app_widget_id", -1)
                putNull("widget_provider")
                put("shortcut_id", item.shortcutId)
                put("is_cover", 0)
            }
            is HomeItem.Folder -> {
                val sx = if (item.isDock) 1 else item.spanX.coerceIn(1, GridCollisionHelper.MAX_BENTO_SPAN_X)
                val sy = if (item.isDock) 1 else item.spanY.coerceIn(1, GridCollisionHelper.MAX_BENTO_SPAN_Y)
                put("item_type", "FOLDER")
                put("page", item.page)
                put("cell_x", item.cellX)
                put("cell_y", item.cellY)
                put("span_x", sx)
                put("span_y", sy)
                put("is_dock", if (item.isDock) 1 else 0)
                put("is_focus_slot", 0)
                putNull("component_key")
                put("title", item.title)
                put("app_widget_id", -1)
                putNull("widget_provider")
                putNull("shortcut_id")
                put("is_cover", if (item.isCoverFolder) 1 else 0)
            }
            is HomeItem.Widget -> {
                put("item_type", "WIDGET")
                put("page", item.page)
                put("cell_x", item.cellX)
                put("cell_y", item.cellY)
                put("span_x", item.spanX)
                put("span_y", item.spanY)
                put("is_dock", 0)
                put("is_focus_slot", if (item.isFocusSlot) 1 else 0)
                putNull("component_key")
                putNull("title")
                put("app_widget_id", item.appWidgetId)
                put("widget_provider", item.provider)
                putNull("shortcut_id")
                put("is_cover", 0)
            }
            is HomeItem.NeuralWidget -> {
                put("item_type", "NEURAL_WIDGET")
                put("page", item.page)
                put("cell_x", item.cellX)
                put("cell_y", item.cellY)
                put("span_x", item.spanX)
                put("span_y", item.spanY)
                put("is_dock", 0)
                put("is_focus_slot", 0)
                put("component_key", item.extensionId)
                putNull("title")
                put("app_widget_id", -1)
                putNull("widget_provider")
                putNull("shortcut_id")
                put("is_cover", 0)
            }
        }
    }

    private fun replaceFolderMembers(db: SQLiteDatabase, folderId: Long, members: List<ComponentKey>) {
        db.delete("folder_members", "folder_id = ?", arrayOf(folderId.toString()))
        members.forEachIndexed { index, key ->
            val cv = ContentValues().apply {
                put("folder_id", folderId)
                put("position", index)
                put("component_key", key.flatten())
            }
            db.insert("folder_members", null, cv)
        }
    }

    companion object {
        private const val DB_NAME = "black_launcher.db"
        const val DB_VERSION = 5
        const val MAX_TAG_LENGTH = 20

        fun normalizeTag(raw: String): String? {
            val cleaned = raw.trim()
                .trimStart('#')
                .trim()
                .lowercase(Locale.ROOT)
                .take(MAX_TAG_LENGTH)
                .trim()
            return cleaned.takeIf { it.isNotEmpty() }
        }
    }
}
