package com.aeroflow.core.model

import kotlinx.serialization.Serializable
import kotlin.math.sqrt

/**
 * Normalized 3D hand landmark coordinate emitted by MediaPipe HandLandmarker.
 * [x] and [y] are normalized to [0f, 1f] relative to image width/height.
 * [z] represents depth relative to the wrist landmark (smaller/more negative = closer to camera).
 */
@Serializable
data class NormalizedLandmark3D(
    val x: Float,
    val y: Float,
    val z: Float = 0f,
    val visibility: Float = 1f,
    val presence: Float = 1f
) {
    fun distanceTo2D(other: NormalizedLandmark3D): Float {
        val dx = x - other.x
        val dy = y - other.y
        return sqrt(dx * dx + dy * dy)
    }

    fun distanceTo3D(other: NormalizedLandmark3D): Float {
        val dx = x - other.x
        val dy = y - other.y
        val dz = z - other.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
}

/**
 * General-purpose 3D point used for normalized feature vectors, trajectories, and geometry helpers.
 */
@Serializable
data class Point3D(
    val x: Float,
    val y: Float,
    val z: Float = 0f
) {
    fun distanceTo(other: Point3D): Float {
        val dx = x - other.x
        val dy = y - other.y
        val dz = z - other.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
}

@Serializable
enum class Handedness {
    LEFT,
    RIGHT,
    UNKNOWN
}

/**
 * Standard 21-point MediaPipe Hand Landmark indices.
 */
object HandLandmarkIndex {
    const val WRIST = 0
    const val THUMB_CMC = 1
    const val THUMB_MCP = 2
    const val THUMB_IP = 3
    const val THUMB_TIP = 4
    const val INDEX_MCP = 5
    const val INDEX_PIP = 6
    const val INDEX_DIP = 7
    const val INDEX_TIP = 8
    const val MIDDLE_MCP = 9
    const val MIDDLE_PIP = 10
    const val MIDDLE_DIP = 11
    const val MIDDLE_TIP = 12
    const val RING_MCP = 13
    const val RING_PIP = 14
    const val RING_DIP = 15
    const val RING_TIP = 16
    const val PINKY_MCP = 17
    const val PINKY_PIP = 18
    const val PINKY_DIP = 19
    const val PINKY_TIP = 20

    const val LANDMARK_COUNT = 21
}

/**
 * A single detected hand frame from the camera/vision pipeline.
 */
@Serializable
data class HandFrame(
    val landmarks: List<NormalizedLandmark3D>,
    val worldLandmarks: List<Point3D> = emptyList(),
    val handedness: Handedness = Handedness.UNKNOWN,
    val handednessScore: Float = 0f,
    val timestampMs: Long,
    val inferenceTimeMs: Long = 0L,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val isMirrored: Boolean = true,
    val handIndex: Int = 0
) {
    val isValid: Boolean
        get() = landmarks.size == HandLandmarkIndex.LANDMARK_COUNT
}

/**
 * Runtime performance presets tuned for budget and mid-range Android devices (e.g. Helio G85).
 */
@Serializable
enum class PerformancePreset(
    val displayName: String,
    val targetWidth: Int,
    val targetHeight: Int,
    val targetFps: Int,
    val minFps: Int,
    val maxFps: Int,
    val maxHands: Int,
    val description: String
) {
    BATTERY_SAVER(
        displayName = "Battery Saver",
        targetWidth = 320,
        targetHeight = 240,
        targetFps = 12,
        minFps = 10,
        maxFps = 12,
        maxHands = 1,
        description = "320×240, ~10–12 FPS, single hand tracking for lowest power draw"
    ),
    BALANCED(
        displayName = "Balanced",
        targetWidth = 480,
        targetHeight = 360,
        targetFps = 18,
        minFps = 15,
        maxFps = 20,
        maxHands = 1,
        description = "480×360, ~15–20 FPS, single hand tracking (recommended default)"
    ),
    PERFORMANCE(
        displayName = "Performance",
        targetWidth = 640,
        targetHeight = 480,
        targetFps = 28,
        minFps = 24,
        maxFps = 30,
        maxHands = 2,
        description = "640×480, ~24–30 FPS, optional two-hand tracking"
    )
}
