package com.example.securedialer.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.securedialer.data.appDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class StorageMode(val label: String) {
    INTERNAL("Internal storage"),
    SD_CARD("External SD card"),
    GOOGLE_DRIVE("Google Drive"),
}

data class RecordingSettings(
    val autoRecord: Boolean = false, // off by default: recording calls is regulated in many places
    val mode: StorageMode = StorageMode.INTERNAL,
    val sdTreeUri: String? = null,
)

class SettingsRepository(context: Context) {

    private val store = context.applicationContext.appDataStore

    val settings: Flow<RecordingSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p ->
            RecordingSettings(
                autoRecord = p[AUTO] ?: false,
                mode = p[MODE]?.let { m -> StorageMode.entries.firstOrNull { it.name == m } } ?: StorageMode.INTERNAL,
                sdTreeUri = p[SD_TREE],
            )
        }

    suspend fun current(): RecordingSettings = settings.first()

    suspend fun setAutoRecord(value: Boolean) = store.edit { it[AUTO] = value }.let { }

    suspend fun setMode(mode: StorageMode) = store.edit { it[MODE] = mode.name }.let { }

    suspend fun setSdTree(uri: String?) = store.edit { p ->
        if (uri == null) p.remove(SD_TREE) else p[SD_TREE] = uri
    }.let { }

    private companion object {
        val AUTO = booleanPreferencesKey("auto_record")
        val MODE = stringPreferencesKey("storage_mode")
        val SD_TREE = stringPreferencesKey("sd_tree_uri")
    }
}
