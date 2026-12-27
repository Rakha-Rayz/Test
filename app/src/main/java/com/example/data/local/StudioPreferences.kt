package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiCommandCategory
import com.example.model.AiPermissionMode
import com.example.model.AutonomousLimits
import com.example.model.ExportFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "echoforge_settings")

data class StudioSettings(
    val aiPermissionMode: AiPermissionMode = AiPermissionMode.APPROVAL,
    val autonomousLimits: AutonomousLimits = AutonomousLimits(),
    val autosaveEnabled: Boolean = true,
    val autosaveIntervalSec: Int = 20,
    val countdownEnabled: Boolean = true,
    val defaultExportFormat: ExportFormat = ExportFormat.WAV,
    val lowLatencyBuffer: Boolean = true,
)

class StudioPreferences(private val context: Context) {

    private object Keys {
        val AI_MODE = stringPreferencesKey("ai_permission_mode")
        val AUTO_CATEGORIES = stringSetPreferencesKey("ai_auto_categories")
        val MAX_TRACKS_PER_ACTION = intPreferencesKey("ai_max_tracks_per_action")
        val MAX_VOLUME_BOOST = floatPreferencesKey("ai_max_volume_boost")
        val AUTOSAVE_ENABLED = booleanPreferencesKey("autosave_enabled")
        val AUTOSAVE_INTERVAL_SEC = intPreferencesKey("autosave_interval_sec")
        val COUNTDOWN_ENABLED = booleanPreferencesKey("recording_countdown_enabled")
        val EXPORT_FORMAT = stringPreferencesKey("default_export_format")
        val LOW_LATENCY = booleanPreferencesKey("low_latency_buffer")
    }

    val settingsFlow: Flow<StudioSettings> = context.studioDataStore.data.map { prefs ->
        val mode = AiPermissionMode.entries.firstOrNull { it.name == prefs[Keys.AI_MODE] }
            ?: AiPermissionMode.APPROVAL
        val catNames = prefs[Keys.AUTO_CATEGORIES]
        val categories = if (catNames == null) {
            AutonomousLimits().allowedCategories
        } else {
            catNames.mapNotNull { name -> AiCommandCategory.entries.firstOrNull { it.name == name } }.toSet()
        }
        val exportFmt = ExportFormat.entries.firstOrNull { it.name == prefs[Keys.EXPORT_FORMAT] }
            ?: ExportFormat.WAV

        StudioSettings(
            aiPermissionMode = mode,
            autonomousLimits = AutonomousLimits(
                allowedCategories = categories,
                maxTracksPerAction = (prefs[Keys.MAX_TRACKS_PER_ACTION] ?: 2).coerceIn(1, 4),
                maxVolumeBoost = (prefs[Keys.MAX_VOLUME_BOOST] ?: 1.15f).coerceIn(0.8f, 1.35f),
            ),
            autosaveEnabled = prefs[Keys.AUTOSAVE_ENABLED] ?: true,
            autosaveIntervalSec = (prefs[Keys.AUTOSAVE_INTERVAL_SEC] ?: 20).coerceIn(10, 120),
            countdownEnabled = prefs[Keys.COUNTDOWN_ENABLED] ?: true,
            defaultExportFormat = exportFmt,
            lowLatencyBuffer = prefs[Keys.LOW_LATENCY] ?: true,
        )
    }

    suspend fun setAiPermissionMode(mode: AiPermissionMode) {
        context.studioDataStore.edit { it[Keys.AI_MODE] = mode.name }
    }

    suspend fun setAutonomousCategory(category: AiCommandCategory, enabled: Boolean) {
        context.studioDataStore.edit { prefs ->
            val current = prefs[Keys.AUTO_CATEGORIES]
                ?: AutonomousLimits().allowedCategories.map { it.name }.toSet()
            prefs[Keys.AUTO_CATEGORIES] = if (enabled) current + category.name else current - category.name
        }
    }

    suspend fun setAutosaveEnabled(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTOSAVE_ENABLED] = enabled }
    }

    suspend fun setCountdownEnabled(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.COUNTDOWN_ENABLED] = enabled }
    }

    suspend fun setDefaultExportFormat(format: ExportFormat) {
        context.studioDataStore.edit { it[Keys.EXPORT_FORMAT] = format.name }
    }

    suspend fun setLowLatencyBuffer(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.LOW_LATENCY] = enabled }
    }
}
