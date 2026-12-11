package com.aliazizdbab.cycleopstimer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aliazizdbab.cycleopstimer.model.AppSettings
import com.aliazizdbab.cycleopstimer.model.DefaultPresets
import com.aliazizdbab.cycleopstimer.model.PersistedTimerSnapshot
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cycle_ops_store")

class AppPreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val PRESETS_JSON = stringPreferencesKey("presets_json")
        val SELECTED_PRESET_ID = stringPreferencesKey("selected_preset_id")
        val SETTINGS_JSON = stringPreferencesKey("settings_json")
        val TIMER_SNAPSHOT_JSON = stringPreferencesKey("timer_snapshot_json")
    }

    val presetsFlow: Flow<List<TimerPreset>> = context.dataStore.data.map { prefs ->
        decodePresets(prefs[Keys.PRESETS_JSON])
    }

    val selectedPresetIdFlow: Flow<String> = context.dataStore.data.map { prefs ->
        val presets = decodePresets(prefs[Keys.PRESETS_JSON])
        val savedId = prefs[Keys.SELECTED_PRESET_ID]
        if (savedId != null && presets.any { it.id == savedId }) {
            savedId
        } else {
            presets.first().id
        }
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.SETTINGS_JSON]
        if (raw.isNullOrBlank()) {
            AppSettings()
        } else {
            runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
        }
    }

    suspend fun getPresets(): List<TimerPreset> = presetsFlow.first()

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun getSelectedPreset(): TimerPreset {
        val presets = getPresets()
        val selectedId = selectedPresetIdFlow.first()
        return presets.firstOrNull { it.id == selectedId } ?: presets.first()
    }

    suspend fun selectPreset(presetId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_PRESET_ID] = presetId
        }
    }

    suspend fun savePreset(preset: TimerPreset) {
        context.dataStore.edit { prefs ->
            val current = decodePresets(prefs[Keys.PRESETS_JSON]).toMutableList()
            val index = current.indexOfFirst { it.id == preset.id }
            if (index >= 0) {
                current[index] = preset.copy(sortOrder = index)
            } else {
                current.add(preset.copy(sortOrder = current.size))
            }
            val normalized = current.mapIndexed { idx, item -> item.copy(sortOrder = idx) }
            prefs[Keys.PRESETS_JSON] = json.encodeToString(normalized)
        }
    }

    suspend fun duplicatePreset(presetId: String, copySuffix: String): TimerPreset? {
        var created: TimerPreset? = null
        context.dataStore.edit { prefs ->
            val current = decodePresets(prefs[Keys.PRESETS_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.id == presetId }
            if (idx >= 0) {
                val original = current[idx]
                val copy = original.copy(
                    id = UUID.randomUUID().toString(),
                    name = "${original.name} ($copySuffix)",
                    phases = original.phases.map { it.copy(id = UUID.randomUUID().toString()) }
                )
                current.add(idx + 1, copy)
                val normalized = current.mapIndexed { i, item -> item.copy(sortOrder = i) }
                prefs[Keys.PRESETS_JSON] = json.encodeToString(normalized)
                created = copy
            }
        }
        return created
    }

    suspend fun movePreset(presetId: String, moveUp: Boolean) {
        context.dataStore.edit { prefs ->
            val current = decodePresets(prefs[Keys.PRESETS_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.id == presetId }
            if (idx < 0) return@edit
            val targetIdx = if (moveUp) idx - 1 else idx + 1
            if (targetIdx !in current.indices) return@edit
            val item = current.removeAt(idx)
            current.add(targetIdx, item)
            val normalized = current.mapIndexed { i, p -> p.copy(sortOrder = i) }
            prefs[Keys.PRESETS_JSON] = json.encodeToString(normalized)
        }
    }

    suspend fun deletePreset(presetId: String): Boolean {
        var deleted = false
        context.dataStore.edit { prefs ->
            val current = decodePresets(prefs[Keys.PRESETS_JSON]).toMutableList()
            if (current.size <= 1) return@edit
            val removed = current.removeAll { it.id == presetId }
            if (removed) {
                val normalized = current.mapIndexed { i, p -> p.copy(sortOrder = i) }
                prefs[Keys.PRESETS_JSON] = json.encodeToString(normalized)
                if (prefs[Keys.SELECTED_PRESET_ID] == presetId) {
                    prefs[Keys.SELECTED_PRESET_ID] = normalized.first().id
                }
                deleted = true
            }
        }
        return deleted
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SETTINGS_JSON]?.let {
                runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull()
            } ?: AppSettings()
            val updated = transform(current)
            prefs[Keys.SETTINGS_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun saveTimerSnapshot(snapshot: PersistedTimerSnapshot?) {
        context.dataStore.edit { prefs ->
            if (snapshot == null) {
                prefs.remove(Keys.TIMER_SNAPSHOT_JSON)
            } else {
                prefs[Keys.TIMER_SNAPSHOT_JSON] = json.encodeToString(snapshot)
            }
        }
    }

    suspend fun loadTimerSnapshot(): PersistedTimerSnapshot? {
        val raw = context.dataStore.data.first()[Keys.TIMER_SNAPSHOT_JSON] ?: return null
        return runCatching { json.decodeFromString<PersistedTimerSnapshot>(raw) }.getOrNull()
    }

    private fun decodePresets(raw: String?): List<TimerPreset> {
        if (raw.isNullOrBlank()) {
            return listOf(DefaultPresets.createPipeOperationsPreset())
        }
        val decoded = runCatching { json.decodeFromString<List<TimerPreset>>(raw) }.getOrNull()
        return if (decoded.isNullOrEmpty()) {
            listOf(DefaultPresets.createPipeOperationsPreset())
        } else {
            decoded.sortedBy { it.sortOrder }
        }
    }
}
