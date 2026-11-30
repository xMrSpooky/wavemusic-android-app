package com.example.wavemusicapp.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.wavemusicapp.player.EqualizerPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.audioEffectsDataStore by preferencesDataStore(name = "wavemusic_audio_effects_prefs")

class AudioEffectsPreferences(private val context: Context) {
    private val eqPresetKey = stringPreferencesKey("eq_preset")

    val equalizerPreset: Flow<EqualizerPreset> = context.audioEffectsDataStore.data.map { prefs ->
        val raw = prefs[eqPresetKey]
        EqualizerPreset.entries.firstOrNull { it.name == raw } ?: EqualizerPreset.NORMAL
    }

    suspend fun setEqualizerPreset(preset: EqualizerPreset) {
        context.audioEffectsDataStore.edit { prefs ->
            prefs[eqPresetKey] = preset.name
        }
    }
}
