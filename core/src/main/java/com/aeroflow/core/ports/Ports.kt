package com.aeroflow.core.ports

import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.AirMouseState
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.DiagnosticMetrics
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.OverlayConfig
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.util.AeroResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for the CameraX + MediaPipe HandLandmarker capture pipeline (:camera-engine).
 */
interface CameraEnginePort {
    val handFrames: Flow<List<HandFrame>>
    val isRunning: StateFlow<Boolean>
    val metrics: StateFlow<DiagnosticMetrics>

    suspend fun start(
        preset: PerformancePreset,
        useFrontCamera: Boolean = true,
        mirrorCamera: Boolean = true
    ): AeroResult<Unit>

    suspend fun stop()

    suspend fun updatePreset(preset: PerformancePreset): AeroResult<Unit>

    fun setPaused(paused: Boolean)
}

/**
 * Contract for the offline gesture recognition engine (:gesture-engine).
 */
interface GestureEnginePort {
    val gestureEvents: Flow<GestureEvent>
    val airMouseState: StateFlow<AirMouseState>

    fun processHandFrames(frames: List<HandFrame>)

    fun updateSettings(settings: AppSettings)

    fun updateCustomGestures(definitions: List<CustomGestureDefinition>)

    fun reset()
}

/**
 * Contract for executing system actions via AccessibilityService and Android system APIs (:accessibility).
 */
interface ActionDispatcherPort {
    val isServiceConnected: StateFlow<Boolean>
    val activePackageName: StateFlow<String>

    suspend fun dispatch(action: ActionConfig): AeroResult<Unit>

    suspend fun moveAirMouse(xNormalized: Float, yNormalized: Float): AeroResult<Unit>

    suspend fun performPinchClick(xNormalized: Float, yNormalized: Float): AeroResult<Unit>

    suspend fun performDrag(
        startXNormalized: Float,
        startYNormalized: Float,
        endXNormalized: Float,
        endYNormalized: Float,
        durationMs: Long
    ): AeroResult<Unit>

    fun canDispatchActions(): Boolean
}

/**
 * Contract for the floating overlay bubble, cursor, and optional skeleton renderer (:overlay).
 */
interface OverlayControllerPort {
    val isShowing: StateFlow<Boolean>

    fun show(config: OverlayConfig)

    fun hide()

    fun updateConfig(config: OverlayConfig)

    fun updateCursor(state: AirMouseState)

    fun updateHandSkeleton(frames: List<HandFrame>)

    fun showGestureFeedback(label: String, confidence: Float)

    fun updateMetrics(metrics: DiagnosticMetrics)
}

/**
 * Repository contract for per-app gesture profiles (:data).
 */
interface ProfileRepository {
    fun observeProfiles(): Flow<List<AppProfile>>

    suspend fun getAllProfiles(): List<AppProfile>

    suspend fun getProfileById(id: String): AppProfile?

    suspend fun findProfileForPackage(packageName: String): AppProfile?

    suspend fun upsertProfile(profile: AppProfile): AeroResult<Unit>

    suspend fun deleteProfile(id: String): AeroResult<Unit>

    suspend fun resetDefaults(): AeroResult<Unit>
}

/**
 * Repository contract for user-recorded custom gestures (:data).
 */
interface CustomGestureRepository {
    fun observeCustomGestures(): Flow<List<CustomGestureDefinition>>

    suspend fun getAllCustomGestures(): List<CustomGestureDefinition>

    suspend fun getById(id: String): CustomGestureDefinition?

    suspend fun upsert(definition: CustomGestureDefinition): AeroResult<Unit>

    suspend fun delete(id: String): AeroResult<Unit>
}

/**
 * Repository contract for global settings (:data).
 */
interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>

    suspend fun getSettings(): AppSettings

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AeroResult<AppSettings>

    suspend fun resetToDefaults(): AeroResult<AppSettings>
}
