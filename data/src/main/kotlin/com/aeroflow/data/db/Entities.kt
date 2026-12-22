package com.aeroflow.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureCategory
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.GestureSample
import com.aeroflow.core.model.SmartScrollConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal val aeroJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = false
}

@Entity(tableName = "custom_gestures")
data class CustomGestureEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mode: String,
    val description: String = "",
    val samplesJson: String = "[]",
    val threshold: Float = 0.78f,
    val enabled: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val category: String = GestureCategory.STATIC_POSE.name,
    val sensitivity: Float = 1.0f,
    val delayMs: Long = 0L,
    val actionJson: String? = null
) {
    fun toDomain(): CustomGestureDefinition {
        val parsedMode = runCatching { GestureMode.valueOf(mode) }.getOrDefault(GestureMode.STATIC_POSE)
        val parsedSamples = runCatching {
            aeroJson.decodeFromString<List<GestureSample>>(samplesJson)
        }.getOrDefault(emptyList())
        return CustomGestureDefinition(
            id = id,
            name = name,
            mode = parsedMode,
            description = description,
            samples = parsedSamples,
            threshold = threshold,
            enabled = enabled,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs
        )
    }

    companion object {
        fun fromDomain(
            definition: CustomGestureDefinition,
            category: GestureCategory = when (definition.mode) {
                GestureMode.STATIC_POSE -> GestureCategory.STATIC_POSE
                GestureMode.DYNAMIC_MOTION -> GestureCategory.DYNAMIC_MOTION
                GestureMode.MULTI_STEP_SEQUENCE -> GestureCategory.ADVANCED
            },
            sensitivity: Float = 1.0f,
            delayMs: Long = 0L,
            action: ActionConfig? = null
        ): CustomGestureEntity {
            return CustomGestureEntity(
                id = definition.id,
                name = definition.name,
                mode = definition.mode.name,
                description = definition.description,
                samplesJson = aeroJson.encodeToString(definition.samples),
                threshold = definition.threshold,
                enabled = definition.enabled,
                createdAtMs = definition.createdAtMs,
                updatedAtMs = definition.updatedAtMs,
                category = category.name,
                sensitivity = sensitivity,
                delayMs = delayMs,
                actionJson = action?.let { aeroJson.encodeToString(it) }
            )
        }
    }
}

@Entity(tableName = "app_profiles")
data class AppProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetPackagesJson: String = "[]",
    val isDefault: Boolean = false,
    val enabled: Boolean = true,
    val priority: Int = 0,
    val smartScrollEnabled: Boolean = true,
    val smartScrollConfigJson: String = "{}",
    val airMouseEnabled: Boolean = false,
    val mappingsJson: String = "[]",
    val updatedAtMs: Long = 0L,
    val preferredTrackingMode: String? = null
) {
    fun toDomain(): AppProfile {
        val packages = runCatching {
            aeroJson.decodeFromString<List<String>>(targetPackagesJson)
        }.getOrDefault(emptyList())
        val mappings = runCatching {
            aeroJson.decodeFromString<List<GestureMapping>>(mappingsJson)
        }.getOrDefault(emptyList())
        val trackingMode = preferredTrackingMode?.let { raw ->
            runCatching { com.aeroflow.core.model.TrackingMode.valueOf(raw) }.getOrNull()
        }
        return AppProfile(
            id = id,
            name = name,
            targetPackages = packages,
            isDefault = isDefault,
            enabled = enabled,
            smartScrollEnabled = smartScrollEnabled,
            airMouseEnabled = airMouseEnabled,
            mappings = mappings,
            updatedAtMs = updatedAtMs,
            preferredTrackingMode = trackingMode
        )
    }

    companion object {
        fun fromDomain(
            profile: AppProfile,
            priority: Int = if (profile.isDefault) -1 else 10,
            smartScrollConfig: SmartScrollConfig = SmartScrollConfig(enabled = profile.smartScrollEnabled)
        ): AppProfileEntity {
            return AppProfileEntity(
                id = profile.id,
                name = profile.name,
                targetPackagesJson = aeroJson.encodeToString(profile.targetPackages),
                isDefault = profile.isDefault,
                enabled = profile.enabled,
                priority = priority,
                smartScrollEnabled = profile.smartScrollEnabled,
                smartScrollConfigJson = aeroJson.encodeToString(smartScrollConfig),
                airMouseEnabled = profile.airMouseEnabled,
                mappingsJson = aeroJson.encodeToString(profile.mappings),
                updatedAtMs = profile.updatedAtMs,
                preferredTrackingMode = profile.preferredTrackingMode?.name
            )
        }
    }
}

@Entity(tableName = "gesture_history")
data class GestureHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val gestureName: String,
    val gestureKey: String,
    val confidence: Float,
    val actionName: String,
    val appPackage: String
)
