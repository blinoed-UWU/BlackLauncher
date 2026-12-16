package com.blacklauncher.app.data

import android.content.Context
import android.net.Uri

class BackupManager(
    private val context: Context,
    private val repository: LauncherRepository
) {
    fun exportToUri(uri: Uri): Result<Int> = runCatching {
        val payload = repository.buildBackupPayload()
        val json = BackupSerializer.toJson(payload)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: error("Не удалось открыть файл для записи")
        payload.homeItems.size
    }

    fun importFromUri(uri: Uri): Result<Int> = runCatching {
        val json = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText()
        } ?: error("Не удалось прочитать файл резервной копии")
        val restored = BackupSerializer.fromJson(json, existingPrefs = repository.prefs.value)
        repository.restoreFromBackupPayload(restored)
        restored.homeItems.size
    }
}
