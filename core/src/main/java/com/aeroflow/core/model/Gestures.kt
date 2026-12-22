package com.aeroflow.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class GestureCategory {
    STATIC_POSE,
    DYNAMIC_MOTION,
    ADVANCED,
    HEAD,
    FACE,
    POSE
}

@Serializable
enum class GestureMode {
    STATIC_POSE,
    DYNAMIC_MOTION,
    MULTI_STEP_SEQUENCE
}

/**
 * Built-in air gestures recognized by AeroFlow's offline gesture engine.
 */
@Serializable
enum class BuiltInGesture(
    val displayName: String,
    val category: GestureCategory,
    val mode: GestureMode,
    val experimental: Boolean = false,
    val defaultEnabled: Boolean = true,
    val description: String = ""
) {
    // Static poses
    OPEN_PALM(
        displayName = "Open Palm",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = true,
        description = "All five fingers extended"
    ),
    CLOSED_FIST(
        displayName = "Closed Fist",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = true,
        description = "All fingers curled into the palm"
    ),
    ONE_FINGER_UP(
        displayName = "One Finger Up",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = true,
        description = "Index finger extended upward"
    ),
    TWO_FINGERS_UP(
        displayName = "Two Fingers Up (Peace)",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = true,
        description = "Index and middle fingers extended in a V"
    ),
    THREE_FINGERS_UP(
        displayName = "Three Fingers Up",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Index, middle, and ring fingers extended"
    ),
    FOUR_FINGERS_UP(
        displayName = "Four Fingers Up",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Four fingers extended with thumb tucked"
    ),
    THUMB_UP(
        displayName = "Thumb Up",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = true,
        description = "Thumb extended upward, other fingers curled"
    ),
    THUMB_DOWN(
        displayName = "Thumb Down",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = true,
        description = "Thumb extended downward, other fingers curled"
    ),
    OK_SIGN(
        displayName = "OK Sign",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = true,
        description = "Thumb and index tips touching, remaining fingers extended"
    ),
    PINCH(
        displayName = "Pinch",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = true,
        description = "Thumb and index finger pinched together"
    ),
    ROCK_SIGN(
        displayName = "Rock Sign",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Index and pinky extended, middle and ring curled"
    ),
    CALL_ME(
        displayName = "Call Me (Shaka)",
        category = GestureCategory.STATIC_POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Thumb and pinky extended"
    ),

    // Dynamic motions
    SWIPE_UP(
        displayName = "Swipe Up",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Quick upward hand movement"
    ),
    SWIPE_DOWN(
        displayName = "Swipe Down",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Quick downward hand movement"
    ),
    SWIPE_LEFT(
        displayName = "Swipe Left",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Quick leftward hand movement"
    ),
    SWIPE_RIGHT(
        displayName = "Swipe Right",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Quick rightward hand movement"
    ),
    AIR_FLICK_UP(
        displayName = "Air Flick Up",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Short upward flick for Reels/Shorts scrolling"
    ),
    AIR_FLICK_DOWN(
        displayName = "Air Flick Down",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Short downward flick for Reels/Shorts scrolling"
    ),
    WAVE(
        displayName = "Wave",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = false,
        description = "Side-to-side open hand wave"
    ),
    CIRCLE_CLOCKWISE(
        displayName = "Circle Clockwise",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = false,
        description = "Index fingertip drawn in a clockwise circle"
    ),
    CIRCLE_COUNTER_CLOCKWISE(
        displayName = "Circle Counter-Clockwise",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = false,
        description = "Index fingertip drawn in a counter-clockwise circle"
    ),
    PUSH_FORWARD(
        displayName = "Push Forward",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = false,
        description = "Hand moved rapidly toward the camera"
    ),
    PULL_BACK(
        displayName = "Pull Back",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = false,
        description = "Hand moved rapidly away from the camera"
    ),
    HOLD_STILL(
        displayName = "Hold Still",
        category = GestureCategory.DYNAMIC_MOTION,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = true,
        description = "Hand held stationary over a dwell threshold"
    ),

    // Advanced / Experimental gestures
    DOUBLE_PINCH(
        displayName = "Double Pinch",
        category = GestureCategory.ADVANCED,
        mode = GestureMode.MULTI_STEP_SEQUENCE,
        experimental = true,
        defaultEnabled = false,
        description = "Two quick thumb-index pinches in succession"
    ),
    PINCH_HOLD(
        displayName = "Pinch & Hold",
        category = GestureCategory.ADVANCED,
        mode = GestureMode.STATIC_POSE,
        experimental = true,
        defaultEnabled = true,
        description = "Sustained pinch for drag or long-press"
    ),
    PINCH_RELEASE(
        displayName = "Pinch Release",
        category = GestureCategory.ADVANCED,
        mode = GestureMode.MULTI_STEP_SEQUENCE,
        experimental = true,
        defaultEnabled = true,
        description = "Release from an active pinch hold"
    ),
    AIR_SNAP(
        displayName = "Air Snap",
        category = GestureCategory.ADVANCED,
        mode = GestureMode.DYNAMIC_MOTION,
        experimental = true,
        defaultEnabled = false,
        description = "Experimental visual finger-snap detection (lighting dependent)"
    ),
    TWO_HAND_ZOOM_IN(
        displayName = "Two-Hand Zoom In",
        category = GestureCategory.ADVANCED,
        mode = GestureMode.DYNAMIC_MOTION,
        experimental = true,
        defaultEnabled = false,
        description = "Requires Performance preset (2 hands moving apart)"
    ),
    TWO_HAND_ZOOM_OUT(
        displayName = "Two-Hand Zoom Out",
        category = GestureCategory.ADVANCED,
        mode = GestureMode.DYNAMIC_MOTION,
        experimental = true,
        defaultEnabled = false,
        description = "Requires Performance preset (2 hands moving together)"
    ),

    // Head pose gestures
    HEAD_NOD_UP(
        displayName = "Head Nod Up",
        category = GestureCategory.HEAD,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Upward pitch nod relative to calibrated neutral head pose"
    ),
    HEAD_NOD_DOWN(
        displayName = "Head Nod Down",
        category = GestureCategory.HEAD,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Downward pitch nod relative to calibrated neutral head pose"
    ),
    HEAD_SHAKE_LEFT(
        displayName = "Head Turn Left",
        category = GestureCategory.HEAD,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Leftward yaw turn relative to calibrated neutral head pose"
    ),
    HEAD_SHAKE_RIGHT(
        displayName = "Head Turn Right",
        category = GestureCategory.HEAD,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = true,
        description = "Rightward yaw turn relative to calibrated neutral head pose"
    ),
    HEAD_TILT_LEFT(
        displayName = "Head Tilt Left",
        category = GestureCategory.HEAD,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Sustained leftward roll tilt"
    ),
    HEAD_TILT_RIGHT(
        displayName = "Head Tilt Right",
        category = GestureCategory.HEAD,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Sustained rightward roll tilt"
    ),

    // Face & Eye blendshape gestures
    DOUBLE_BLINK(
        displayName = "Double Blink",
        category = GestureCategory.FACE,
        mode = GestureMode.MULTI_STEP_SEQUENCE,
        defaultEnabled = true,
        description = "Two intentional blinks within refractory window"
    ),
    LONG_BLINK(
        displayName = "Long Blink",
        category = GestureCategory.FACE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Sustained intentional blink hold"
    ),
    WINK_LEFT(
        displayName = "Wink Left",
        category = GestureCategory.FACE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Left eye closed while right eye stays open"
    ),
    WINK_RIGHT(
        displayName = "Wink Right",
        category = GestureCategory.FACE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Right eye closed while left eye stays open"
    ),
    EYEBROW_RAISE(
        displayName = "Eyebrow Raise",
        category = GestureCategory.FACE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Intentional eyebrow lift above neutral baseline"
    ),
    JAW_OPEN_HOLD(
        displayName = "Jaw Open Hold",
        category = GestureCategory.FACE,
        mode = GestureMode.STATIC_POSE,
        experimental = true,
        defaultEnabled = false,
        description = "Experimental sustained jaw-open hold"
    ),
    SMILE_HOLD(
        displayName = "Smile Hold",
        category = GestureCategory.FACE,
        mode = GestureMode.STATIC_POSE,
        experimental = true,
        defaultEnabled = false,
        description = "Experimental sustained smile expression hold"
    ),

    // Pose Lite gestures
    ARM_RAISE_LEFT(
        displayName = "Raise Left Arm",
        category = GestureCategory.POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Left wrist raised above shoulder level"
    ),
    ARM_RAISE_RIGHT(
        displayName = "Raise Right Arm",
        category = GestureCategory.POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Right wrist raised above shoulder level"
    ),
    LEAN_LEFT(
        displayName = "Lean Left",
        category = GestureCategory.POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Torso leaned left relative to neutral shoulders"
    ),
    LEAN_RIGHT(
        displayName = "Lean Right",
        category = GestureCategory.POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Torso leaned right relative to neutral shoulders"
    ),
    SHOULDER_SHRUG(
        displayName = "Shoulder Shrug",
        category = GestureCategory.POSE,
        mode = GestureMode.DYNAMIC_MOTION,
        defaultEnabled = false,
        description = "Quick upward shrug of both shoulders"
    ),
    POSTURE_ABSENT(
        displayName = "User Left Frame",
        category = GestureCategory.POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Triggered when upper-body presence leaves the camera frame"
    ),
    POSTURE_RETURNED(
        displayName = "User Returned",
        category = GestureCategory.POSE,
        mode = GestureMode.STATIC_POSE,
        defaultEnabled = false,
        description = "Triggered when upper-body presence returns to the camera frame"
    )
}

/**
 * Uniquely identifies either a built-in gesture or a user-recorded custom gesture.
 */
@Serializable
sealed class GestureIdentifier {
    abstract val storageKey: String
    abstract val displayName: String

    @Serializable
    data class BuiltIn(val gesture: BuiltInGesture) : GestureIdentifier() {
        override val storageKey: String get() = "builtin:${gesture.name}"
        override val displayName: String get() = gesture.displayName
    }

    @Serializable
    data class Custom(val id: String, val name: String) : GestureIdentifier() {
        override val storageKey: String get() = "custom:$id"
        override val displayName: String get() = name
    }
}

/**
 * Recognition hysteresis lifecycle state used to prevent flicker and double-triggers.
 */
@Serializable
enum class HysteresisState {
    IDLE,
    ARMED,
    TRIGGERED,
    COOLDOWN
}

/**
 * Output event emitted by the gesture engine when a gesture passes confidence and cooldown gates.
 */
@Serializable
data class GestureEvent(
    val identifier: GestureIdentifier,
    val confidence: Float,
    val stability: Float,
    val handedness: Handedness,
    val timestampMs: Long,
    val metadata: Map<String, String> = emptyMap(),
    val hysteresisState: HysteresisState = HysteresisState.TRIGGERED,
    val pinchDistanceRatio: Float = 1f,
    val activeSequenceStep: Int = 0,
    val activeSequenceTotal: Int = 0
)

/**
 * A single recorded training sample for a custom gesture.
 * [normalizedFeatures] holds wrist-relative, scale-normalized landmarks or motion deltas.
 */
@Serializable
data class GestureSample(
    val id: String,
    val mode: GestureMode,
    val normalizedFeatures: List<Point3D>,
    val motionSequence: List<List<Point3D>> = emptyList(),
    val durationMs: Long = 0L,
    val recordedAtMs: Long
)

/**
 * User-defined custom gesture trained via few-shot examples in the Custom Gesture Lab.
 */
@Serializable
data class CustomGestureDefinition(
    val id: String,
    val name: String,
    val mode: GestureMode,
    val description: String = "",
    val samples: List<GestureSample> = emptyList(),
    val threshold: Float = 0.78f,
    val enabled: Boolean = true,
    val createdAtMs: Long,
    val updatedAtMs: Long
)
