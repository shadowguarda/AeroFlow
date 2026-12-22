package com.aeroflow.data.backup

import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.ports.CustomGestureRepository
import com.aeroflow.core.ports.ProfileRepository
import com.aeroflow.core.ports.SettingsRepository
import com.aeroflow.core.util.AeroResult
import com.aeroflow.data.db.GestureHistoryRepository
import com.aeroflow.data.db.RoomCustomGestureRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class AeroFlowBackup(
    val schemaVersion: Int = AeroFlowBackupManager.CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val appSettings: AppSettings? = null,
    val customGestures: List<CustomGestureDefinition> = emptyList(),
    val profiles: List<AppProfile> = emptyList()
)

data class ImportSummary(
    val importedGestures: Int,
    val importedProfiles: Int,
    val settingsRestored: Boolean
)

/**
 * Handles strict JSON backup export, validation, import, and safe deletion of user gesture data.
 */
object AeroFlowBackupManager {
    const val CURRENT_SCHEMA_VERSION = 1

    private val backupJson = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    fun exportToJson(
        settings: AppSettings? = null,
        customGestures: List<CustomGestureDefinition> = emptyList(),
        profiles: List<AppProfile> = emptyList(),
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val payload = AeroFlowBackup(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            exportedAtMs = exportedAtMs,
            appSettings = settings,
            customGestures = customGestures,
            profiles = profiles
        )
        return backupJson.encodeToString(payload)
    }

    fun parseAndValidate(rawJson: String): AeroResult<AeroFlowBackup> {
        if (rawJson.isBlank()) {
            return AeroResult.Error("Backup JSON is empty.")
        }

        val backup = try {
            backupJson.decodeFromString<AeroFlowBackup>(rawJson)
        } catch (e: Exception) {
            return AeroResult.Error("Malformed backup JSON: ${e.message ?: "invalid syntax"}", e)
        }

        if (backup.schemaVersion != CURRENT_SCHEMA_VERSION) {
            return AeroResult.Error(
                "Unsupported backup schema version ${backup.schemaVersion}. Expected $CURRENT_SCHEMA_VERSION."
            )
        }

        backup.appSettings?.let { settings ->
            val settingsError = validateSettings(settings)
            if (settingsError != null) return AeroResult.Error(settingsError)
        }

        for (gesture in backup.customGestures) {
            val gestureError = validateCustomGesture(gesture)
            if (gestureError != null) return AeroResult.Error(gestureError)
        }

        for (profile in backup.profiles) {
            val profileError = validateProfile(profile)
            if (profileError != null) return AeroResult.Error(profileError)
        }

        return AeroResult.Success(backup)
    }

    suspend fun importFromJson(
        rawJson: String,
        settingsRepository: SettingsRepository? = null,
        customGestureRepository: CustomGestureRepository? = null,
        profileRepository: ProfileRepository? = null,
        replaceExistingGestures: Boolean = false
    ): AeroResult<ImportSummary> {
        val parsed = parseAndValidate(rawJson)
        val backup = when (parsed) {
            is AeroResult.Error -> return parsed
            is AeroResult.Success -> parsed.data
        }

        var settingsRestored = false
        if (backup.appSettings != null && settingsRepository != null) {
            val res = settingsRepository.updateSettings { backup.appSettings }
            if (res is AeroResult.Error) return AeroResult.Error(res.message, res.cause)
            settingsRestored = true
        }

        var importedGestures = 0
        if (customGestureRepository != null) {
            if (replaceExistingGestures && customGestureRepository is RoomCustomGestureRepository) {
                customGestureRepository.deleteAll()
            }
            for (gesture in backup.customGestures) {
                val res = customGestureRepository.upsert(gesture)
                if (res is AeroResult.Error) return AeroResult.Error(res.message, res.cause)
                importedGestures++
            }
        }

        var importedProfiles = 0
        if (profileRepository != null) {
            for (profile in backup.profiles) {
                val res = profileRepository.upsertProfile(profile)
                if (res is AeroResult.Error) return AeroResult.Error(res.message, res.cause)
                importedProfiles++
            }
        }

        return AeroResult.Success(
            ImportSummary(
                importedGestures = importedGestures,
                importedProfiles = importedProfiles,
                settingsRestored = settingsRestored
            )
        )
    }

    suspend fun deleteAllCustomGestureData(
        customGestureRepository: RoomCustomGestureRepository,
        historyRepository: GestureHistoryRepository
    ): AeroResult<Unit> {
        val gestureRes = customGestureRepository.deleteAll()
        if (gestureRes is AeroResult.Error) return gestureRes
        return historyRepository.clear()
    }

    private fun validateSettings(s: AppSettings): String? {
        if (s.globalSensitivity <= 0f || s.globalSensitivity > 5f) {
            return "Invalid globalSensitivity: ${s.globalSensitivity}"
        }
        if (s.globalCooldownMs < 0L) {
            return "Negative globalCooldownMs: ${s.globalCooldownMs}"
        }
        if (s.minConfidenceThreshold < 0f || s.minConfidenceThreshold > 1f) {
            return "Invalid minConfidenceThreshold: ${s.minConfidenceThreshold}"
        }
        if (s.airMouseDwellClickMs < 0L) {
            return "Negative airMouseDwellClickMs: ${s.airMouseDwellClickMs}"
        }
        if (s.overlayConfig.opacity !in 0f..1f) {
            return "Invalid overlay opacity: ${s.overlayConfig.opacity}"
        }
        if (s.smartScrollConfig.speedMultiplier <= 0f) {
            return "Invalid smartScroll speedMultiplier: ${s.smartScrollConfig.speedMultiplier}"
        }
        if (s.smartScrollConfig.smoothingAlpha !in 0f..1f) {
            return "Invalid smartScroll smoothingAlpha: ${s.smartScrollConfig.smoothingAlpha}"
        }
        if (s.smartScrollConfig.deadZone !in 0f..0.5f) {
            return "Invalid smartScroll deadZone: ${s.smartScrollConfig.deadZone}"
        }
        if (s.sleepEyesClosedTimeoutMs !in 4000L..15000L) {
            return "Invalid sleepEyesClosedTimeoutMs: ${s.sleepEyesClosedTimeoutMs} (expected 4000..15000)"
        }
        if (s.awayTimeoutMs !in 2000L..30000L) {
            return "Invalid awayTimeoutMs: ${s.awayTimeoutMs} (expected 2000..30000)"
        }
        if (s.autoHideCursorTimeoutMs !in 500L..60000L) {
            return "Invalid autoHideCursorTimeoutMs: ${s.autoHideCursorTimeoutMs} (expected 500..60000)"
        }
        if (s.mediaSeekStepSeconds !in 5..30) {
            return "Invalid mediaSeekStepSeconds: ${s.mediaSeekStepSeconds} (expected 5..30)"
        }
        if (s.ringLauncherSlices.size !in 1..12) {
            return "Invalid ringLauncherSlices count: ${s.ringLauncherSlices.size} (expected 1..12)"
        }
        return null
    }

    private fun validateCustomGesture(g: CustomGestureDefinition): String? {
        if (g.id.isBlank()) return "Custom gesture has blank id."
        if (g.name.isBlank()) return "Custom gesture '${g.id}' has blank name."
        if (g.threshold <= 0f || g.threshold > 1f) {
            return "Custom gesture '${g.name}' has out-of-range threshold: ${g.threshold}"
        }
        for (sample in g.samples) {
            if (sample.id.isBlank()) {
                return "Custom gesture '${g.name}' contains a sample with blank id."
            }
            if (sample.durationMs < 0L) {
                return "Custom gesture '${g.name}' contains a sample with negative durationMs."
            }
        }
        return null
    }

    private fun validateProfile(p: AppProfile): String? {
        if (p.id.isBlank()) return "Profile has blank id."
        if (p.name.isBlank()) return "Profile '${p.id}' has blank name."
        for (m in p.mappings) {
            if (m.id.isBlank()) return "Profile '${p.name}' has a mapping with blank id."
            if (m.sensitivity <= 0f || m.sensitivity > 5f) {
                return "Mapping '${m.id}' in profile '${p.name}' has invalid sensitivity: ${m.sensitivity}"
            }
            if (m.minConfidence !in 0f..1f) {
                return "Mapping '${m.id}' in profile '${p.name}' has invalid minConfidence: ${m.minConfidence}"
            }
            if (m.cooldownMs < 0L) {
                return "Mapping '${m.id}' in profile '${p.name}' has negative cooldownMs: ${m.cooldownMs}"
            }
            if (m.action.durationMs < 0L) {
                return "Mapping '${m.id}' in profile '${p.name}' has negative action durationMs."
            }
        }
        return null
    }
}
