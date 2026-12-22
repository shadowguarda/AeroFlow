package com.aeroflow.core.model

import kotlinx.serialization.Serializable

/**
 * Multi-modal on-device tracking mode routed by AeroFlow's TrackerRouter.
 */
@Serializable
enum class TrackingMode(
    val displayName: String,
    val shortCode: String,
    val description: String
) {
    HAND(
        displayName = "Hand",
        shortCode = "H",
        description = "21-point hand landmarks for air gestures, pinches, and Air Mouse"
    ),
    HEAD(
        displayName = "Head",
        shortCode = "Hd",
        description = "Face-mesh head pose (yaw, pitch, roll) relative to neutral calibration"
    ),
    FACE_EXPRESSION(
        displayName = "Face & Eye",
        shortCode = "F",
        description = "Eye blinks, winks, eyebrow raises, jaw open, and smile blendshapes"
    ),
    POSE(
        displayName = "Pose Lite",
        shortCode = "P",
        description = "Upper-body pose for arm raises, leans, shrugs, and presence detection"
    ),
    FUSION(
        displayName = "Fusion (Hand + Head)",
        shortCode = "H+Hd",
        description = "Primary hand tracking paired with cadenced head pose & optional expressions"
    )
}

@Serializable
enum class LiveMonitorScaleMode {
    FIT,
    FILL
}

@Serializable
enum class ThermalGuardState {
    NORMAL,
    WARM,
    THROTTLED,
    LOW_BATTERY
}

@Serializable
enum class IntentClutchMode {
    OFF,
    PALM_FACING,
    GAZE_FORWARD,
    EYEBROW_HOLD
}

@Serializable
data class OverlayLayerConfig(
    val showSkeletonOrMesh: Boolean = true,
    val showHeadGizmo: Boolean = true,
    val showPinchAndTrails: Boolean = true,
    val showFpsHud: Boolean = true,
    val mirrorPreview: Boolean = true,
    val scaleMode: LiveMonitorScaleMode = LiveMonitorScaleMode.FIT
)

/**
 * Head orientation in degrees derived from MediaPipe FaceLandmarker transformation matrix
 * or canonical facial landmark geometry, paired with a neutral calibration baseline.
 */
@Serializable
data class HeadPoseState(
    val yawDeg: Float,
    val pitchDeg: Float,
    val rollDeg: Float,
    val neutralYawDeg: Float = 0f,
    val neutralPitchDeg: Float = 0f,
    val neutralRollDeg: Float = 0f,
    val confidence: Float = 0f,
    val timestampMs: Long = 0L
) {
    val relativeYawDeg: Float get() = yawDeg - neutralYawDeg
    val relativePitchDeg: Float get() = pitchDeg - neutralPitchDeg
    val relativeRollDeg: Float get() = rollDeg - neutralRollDeg
}

/**
 * Normalized [0f, 1f] facial expression blendshape scores from MediaPipe FaceLandmarker.
 */
@Serializable
data class FaceBlendshapeState(
    val leftBlink: Float = 0f,
    val rightBlink: Float = 0f,
    val browInnerUp: Float = 0f,
    val browOuterUpLeft: Float = 0f,
    val browOuterUpRight: Float = 0f,
    val jawOpen: Float = 0f,
    val mouthSmileLeft: Float = 0f,
    val mouthSmileRight: Float = 0f,
    val timestampMs: Long = 0L
)

/**
 * Simplified pose frame emitted by MediaPipe PoseLandmarker Lite.
 */
@Serializable
data class PoseFrame(
    val landmarks: List<NormalizedLandmark3D> = emptyList(),
    val visibility: Float = 0f,
    val timestampMs: Long = 0L,
    val isPresent: Boolean = false
)

/**
 * Unified multi-modal frame envelope passed through the Movement Catcher & gesture engine.
 */
@Serializable
data class TrackingFrame(
    val mode: TrackingMode,
    val handFrame: HandFrame? = null,
    val headPose: HeadPoseState? = null,
    val blendshapes: FaceBlendshapeState? = null,
    val poseFrame: PoseFrame? = null,
    val timestampMs: Long = 0L
)

/**
 * Availability of offline MediaPipe `.task` model bundles inside `app/src/main/assets/`.
 */
@Serializable
data class ModelAssetStatus(
    val handReady: Boolean = false,
    val faceReady: Boolean = false,
    val poseReady: Boolean = false
)
