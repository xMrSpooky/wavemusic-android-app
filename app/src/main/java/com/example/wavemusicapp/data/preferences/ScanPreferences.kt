package com.example.wavemusicapp.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.wavemusicapp.model.ScanSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.scanDataStore by preferencesDataStore(name = "wavemusic_scan_prefs")

class ScanPreferences(private val context: Context) {
    private val excludeWhatsAppKey = booleanPreferencesKey("exclude_whatsapp")
    private val excludeShortAudioKey = booleanPreferencesKey("exclude_short_audio")
    private val excludedFoldersKey = stringSetPreferencesKey("excluded_folders")

    val scanSettings: Flow<ScanSettings> = context.scanDataStore.data.map { prefs ->
        ScanSettings(
            excludeWhatsApp = prefs[excludeWhatsAppKey] ?: true,
            excludeShortAudio = prefs[excludeShortAudioKey] ?: false,
            excludedFolders = prefs[excludedFoldersKey] ?: emptySet()
        )
    }

    suspend fun setExcludeWhatsApp(enabled: Boolean) {
        context.scanDataStore.edit { prefs ->
            prefs[excludeWhatsAppKey] = enabled
        }
    }

    suspend fun setExcludeShortAudio(enabled: Boolean) {
        context.scanDataStore.edit { prefs ->
            prefs[excludeShortAudioKey] = enabled
        }
    }

    suspend fun addExcludedFolder(folderPath: String) {
        val normalized = normalizeFolderPath(folderPath)
        if (normalized.isEmpty()) return
        context.scanDataStore.edit { prefs ->
            val current = prefs[excludedFoldersKey] ?: emptySet()
            prefs[excludedFoldersKey] = current + normalized
        }
    }

    suspend fun removeExcludedFolder(folderPath: String) {
        val normalized = normalizeFolderPath(folderPath)
        context.scanDataStore.edit { prefs ->
            val current = prefs[excludedFoldersKey] ?: emptySet()
            prefs[excludedFoldersKey] = current - normalized
        }
    }

    suspend fun toggleExcludedFolder(folderPath: String) {
        val normalized = normalizeFolderPath(folderPath)
        if (normalized.isEmpty()) return
        context.scanDataStore.edit { prefs ->
            val current = prefs[excludedFoldersKey] ?: emptySet()
            prefs[excludedFoldersKey] = if (normalized in current) {
                current - normalized
            } else {
                current + normalized
            }
        }
    }

    companion object {
        fun normalizeFolderPath(raw: String): String {
            return raw.trim().trim('/')
        }
    }
}
