package com.aeroflow.camera

import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.util.AeroFlowConstants

/**
 * Configuration parameters for MediaPipe [com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker].
 * Defaults to CPU delegate for broad compatibility and stability on mid-range SoCs (e.g. Helio G85).
 */
data class HandLandmarkerConfig(
    val modelAssetPath: String = AeroFlowConstants.HAND_LANDMARKER_MODEL_ASSET,
    val numHands: Int = 1,
    val minHandDetectionConfidence: Float = 0.5f,
    val minHandPresenceConfidence: Float = 0.5f,
    val minTrackingConfidence: Float = 0.5f,
    val preferGpuDelegate: Boolean = false
) {
    companion object {
        fun fromPreset(
            preset: PerformancePreset,
            settings: AppSettings? = null,
            preferGpuDelegate: Boolean = false
        ): HandLandmarkerConfig {
            val baseConfidence = settings?.minConfidenceThreshold?.coerceIn(0.3f, 0.9f)
            return HandLandmarkerConfig(
                modelAssetPath = AeroFlowConstants.HAND_LANDMARKER_MODEL_ASSET,
                numHands = preset.maxHands.coerceIn(1, 2),
                minHandDetectionConfidence = baseConfidence ?: when (preset) {
                    PerformancePreset.BATTERY_SAVER -> 0.55f
                    PerformancePreset.BALANCED -> 0.50f
                    PerformancePreset.PERFORMANCE -> 0.45f
                },
                minHandPresenceConfidence = when (preset) {
                    PerformancePreset.BATTERY_SAVER -> 0.55f
                    PerformancePreset.BALANCED -> 0.50f
                    PerformancePreset.PERFORMANCE -> 0.45f
                },
                minTrackingConfidence = when (preset) {
                    PerformancePreset.BATTERY_SAVER -> 0.55f
                    PerformancePreset.BALANCED -> 0.50f
                    PerformancePreset.PERFORMANCE -> 0.45f
                },
                preferGpuDelegate = preferGpuDelegate
            )
        }
    }
}
