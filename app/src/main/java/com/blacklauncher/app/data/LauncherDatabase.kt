package com.blacklauncher.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.neural.ExtensionKind
import com.blacklauncher.app.neural.NeuralExtension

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
                shortcut_id TEXT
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
                last_launch_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_home_items_page ON home_items(page, is_dock)")
        createNeuralExtensionsTable(db)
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
            runCatching { db.execSQL("ALTER TABLE home_items ADD COLUMN shortcut_id TEXT") }
        }
        if (oldVersion < 3) {
            runCatching { createNeuralExtensionsTable(db) }
        }
    }

    fun loadAllOverrides(): Map<ComponentKey, AppOverrideRecord> {
        val result = HashMap<ComponentKey, AppOverrideRecord>()
        readableDatabase.rawQuery(
            "SELECT component_key, custom_label, is_hidden, is_favorite, favorite_rank, launch_count FROM app_overrides",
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
                    launchCount = c.getInt(5)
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
            put("last_launch_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("app_overrides", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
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
                   is_dock, is_focus_slot, component_key, title, app_widget_id, widget_provider, shortcut_id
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

                when (type) {
                    "APP" -> {
                        val key = compKeyStr?.let { ComponentKey.parse(it) } ?: continue
                        items.add(HomeItem.AppShortcut(id, page, cellX, cellY, isDock, key, title))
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
                        items.add(
                            HomeItem.Folder(
                                id = id,
                                page = page,
                                cellX = cellX,
                                cellY = cellY,
                                isDock = isDock,
                                title = title?.takeIf { it.isNotBlank() } ?: "Папка",
                                members = members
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
        neuralExtensions: List<NeuralExtension> = emptyList()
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

            for (o in overrides) {
                val cv = ContentValues().apply {
                    put("component_key", o.key.flatten())
                    put("custom_label", o.customLabel)
                    put("is_hidden", if (o.isHidden) 1 else 0)
                    put("is_favorite", if (o.isFavorite) 1 else 0)
                    put("favorite_rank", o.favoriteRank)
                    put("launch_count", o.launchCount)
                    put("last_launch_ms", System.currentTimeMillis())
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

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun contentValuesFor(item: HomeItem): ContentValues = ContentValues().apply {
        when (item) {
            is HomeItem.AppShortcut -> {
                put("item_type", "APP")
                put("page", item.page)
                put("cell_x", item.cellX)
                put("cell_y", item.cellY)
                put("span_x", 1)
                put("span_y", 1)
                put("is_dock", if (item.isDock) 1 else 0)
                put("is_focus_slot", 0)
                put("component_key", item.key.flatten())
                put("title", item.customTitle)
                put("app_widget_id", -1)
                putNull("widget_provider")
                putNull("shortcut_id")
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
            }
            is HomeItem.Folder -> {
                put("item_type", "FOLDER")
                put("page", item.page)
                put("cell_x", item.cellX)
                put("cell_y", item.cellY)
                put("span_x", 1)
                put("span_y", 1)
                put("is_dock", if (item.isDock) 1 else 0)
                put("is_focus_slot", 0)
                putNull("component_key")
                put("title", item.title)
                put("app_widget_id", -1)
                putNull("widget_provider")
                putNull("shortcut_id")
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
        private const val DB_VERSION = 3
    }
}
