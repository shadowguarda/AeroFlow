package com.aeroflow.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.ports.SettingsRepository
import com.aeroflow.core.util.AeroResult
import com.aeroflow.data.db.aeroJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

private val Context.aeroFlowSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aeroflow_settings"
)

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>
) : SettingsRepository {

    constructor(context: Context) : this(context.applicationContext.aeroFlowSettingsDataStore)

    private val settingsKey = stringPreferencesKey("app_settings_json")

    override fun observeSettings(): Flow<AppSettings> =
        dataStore.data.map { prefs ->
            decodeOrDefault(prefs[settingsKey])
        }

    override suspend fun getSettings(): AppSettings =
        decodeOrDefault(dataStore.data.first()[settingsKey])

    override suspend fun updateSettings(
        transform: (AppSettings) -> AppSettings
    ): AeroResult<AppSettings> = runCatching {
        var updated = AppSettings()
        dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[settingsKey])
            updated = transform(current)
            prefs[settingsKey] = aeroJson.encodeToString(updated)
        }
        updated
    }.fold(
        onSuccess = { AeroResult.Success(it) },
        onFailure = { AeroResult.Error(it.message ?: "Failed to persist settings", it) }
    )

    override suspend fun resetToDefaults(): AeroResult<AppSettings> = runCatching {
        val defaults = AppSettings()
        dataStore.edit { prefs ->
            prefs[settingsKey] = aeroJson.encodeToString(defaults)
        }
        defaults
    }.fold(
        onSuccess = { AeroResult.Success(it) },
        onFailure = { AeroResult.Error(it.message ?: "Failed to reset settings", it) }
    )

    private fun decodeOrDefault(raw: String?): AppSettings {
        if (raw.isNullOrBlank()) return AppSettings()
        return runCatching { aeroJson.decodeFromString<AppSettings>(raw) }
            .getOrDefault(AppSettings())
    }
}
