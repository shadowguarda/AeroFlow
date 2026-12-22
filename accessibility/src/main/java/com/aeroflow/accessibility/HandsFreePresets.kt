package com.aeroflow.accessibility

import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.model.SmartScrollConfig
import com.aeroflow.core.model.TrackingMode

/**
 * Built-in hands-free multi-modal presets that configure both gesture mappings
 * and the preferred [TrackingMode] for common real-world scenarios.
 */
object HandsFreePresets {

    const val PRESET_COOKING_ID = "preset_handsfree_cooking"
    const val PRESET_READING_ID = "preset_handsfree_reading"
    const val PRESET_WORKOUT_ID = "preset_handsfree_workout"

    /**
     * **Cooking / Eating** (`TrackingMode.HEAD`):
     * - Head nod down/up -> scroll recipe down/up
     * - Head turn left -> Back
     * - Wink right -> Play/Pause timers or video
     */
    fun cookingEatingProfile(updatedAtMs: Long = 0L): AppProfile = AppProfile(
        id = PRESET_COOKING_ID,
        name = "Cooking / Eating",
        targetPackages = emptyList(),
        isDefault = false,
        enabled = true,
        smartScrollEnabled = true,
        airMouseEnabled = false,
        preferredTrackingMode = TrackingMode.HEAD,
        updatedAtMs = updatedAtMs,
        mappings = listOf(
            mapping(
                id = "cook_nod_down",
                gesture = BuiltInGesture.HEAD_NOD_DOWN,
                action = ActionConfig(ActionType.SCROLL_DOWN, intensity = 0.9f),
                cooldownMs = 550L,
                profileId = PRESET_COOKING_ID
            ),
            mapping(
                id = "cook_nod_up",
                gesture = BuiltInGesture.HEAD_NOD_UP,
                action = ActionConfig(ActionType.SCROLL_UP, intensity = 0.9f),
                cooldownMs = 550L,
                profileId = PRESET_COOKING_ID
            ),
            mapping(
                id = "cook_shake_left",
                gesture = BuiltInGesture.HEAD_SHAKE_LEFT,
                action = ActionConfig(ActionType.BACK),
                cooldownMs = 700L,
                profileId = PRESET_COOKING_ID
            ),
            mapping(
                id = "cook_wink_pause",
                gesture = BuiltInGesture.WINK_RIGHT,
                action = ActionConfig(ActionType.MEDIA_PLAY_PAUSE),
                cooldownMs = 800L,
                profileId = PRESET_COOKING_ID
            )
        )
    )

    /**
     * **Reading** (`TrackingMode.FACE_EXPRESSION`):
     * - Wink right / left -> flip pages forward / backward
     * - Long blink -> Play / Pause ambient audio or TTS
     * - Eyebrow raise -> Quick Settings
     */
    fun readingProfile(updatedAtMs: Long = 0L): AppProfile = AppProfile(
        id = PRESET_READING_ID,
        name = "Reading",
        targetPackages = emptyList(),
        isDefault = false,
        enabled = true,
        smartScrollEnabled = true,
        airMouseEnabled = false,
        preferredTrackingMode = TrackingMode.FACE_EXPRESSION,
        updatedAtMs = updatedAtMs,
        mappings = listOf(
            mapping(
                id = "read_wink_next",
                gesture = BuiltInGesture.WINK_RIGHT,
                action = ActionConfig(
                    actionType = ActionType.PAGE_SCROLL,
                    intensity = 1.0f,
                    extras = mapOf("direction" to "DOWN")
                ),
                cooldownMs = 600L,
                profileId = PRESET_READING_ID
            ),
            mapping(
                id = "read_wink_prev",
                gesture = BuiltInGesture.WINK_LEFT,
                action = ActionConfig(
                    actionType = ActionType.PAGE_SCROLL,
                    intensity = 1.0f,
                    extras = mapOf("direction" to "UP")
                ),
                cooldownMs = 600L,
                profileId = PRESET_READING_ID
            ),
            mapping(
                id = "read_long_blink_play",
                gesture = BuiltInGesture.LONG_BLINK,
                action = ActionConfig(ActionType.MEDIA_PLAY_PAUSE),
                cooldownMs = 900L,
                profileId = PRESET_READING_ID
            ),
            mapping(
                id = "read_eyebrow_qs",
                gesture = BuiltInGesture.EYEBROW_RAISE,
                action = ActionConfig(ActionType.QUICK_SETTINGS),
                cooldownMs = 900L,
                profileId = PRESET_READING_ID
            )
        )
    )

    /**
     * **Workout** (`TrackingMode.POSE`):
     * - Raise right arm -> Next Track
     * - Raise left arm -> Play / Pause
     * - Lean left -> Back
     * - Lean right -> Previous Track
     * - Posture absent -> Play / Pause guard
     */
    fun workoutProfile(updatedAtMs: Long = 0L): AppProfile = AppProfile(
        id = PRESET_WORKOUT_ID,
        name = "Workout",
        targetPackages = emptyList(),
        isDefault = false,
        enabled = true,
        smartScrollEnabled = false,
        airMouseEnabled = false,
        preferredTrackingMode = TrackingMode.POSE,
        updatedAtMs = updatedAtMs,
        mappings = listOf(
            mapping(
                id = "workout_arm_right_next",
                gesture = BuiltInGesture.ARM_RAISE_RIGHT,
                action = ActionConfig(ActionType.MEDIA_NEXT),
                cooldownMs = 900L,
                profileId = PRESET_WORKOUT_ID
            ),
            mapping(
                id = "workout_arm_left_play",
                gesture = BuiltInGesture.ARM_RAISE_LEFT,
                action = ActionConfig(ActionType.MEDIA_PLAY_PAUSE),
                cooldownMs = 900L,
                profileId = PRESET_WORKOUT_ID
            ),
            mapping(
                id = "workout_lean_left_back",
                gesture = BuiltInGesture.LEAN_LEFT,
                action = ActionConfig(ActionType.BACK),
                cooldownMs = 800L,
                profileId = PRESET_WORKOUT_ID
            ),
            mapping(
                id = "workout_lean_right_prev",
                gesture = BuiltInGesture.LEAN_RIGHT,
                action = ActionConfig(ActionType.MEDIA_PREV),
                cooldownMs = 900L,
                profileId = PRESET_WORKOUT_ID
            ),
            mapping(
                id = "workout_posture_guard",
                gesture = BuiltInGesture.POSTURE_ABSENT,
                action = ActionConfig(ActionType.MEDIA_PLAY_PAUSE),
                cooldownMs = 1500L,
                profileId = PRESET_WORKOUT_ID
            )
        )
    )

    fun allPresets(updatedAtMs: Long = 0L): List<AppProfile> = listOf(
        cookingEatingProfile(updatedAtMs),
        readingProfile(updatedAtMs),
        workoutProfile(updatedAtMs)
    )

    fun findById(presetId: String, updatedAtMs: Long = 0L): AppProfile? = when (presetId) {
        PRESET_COOKING_ID -> cookingEatingProfile(updatedAtMs)
        PRESET_READING_ID -> readingProfile(updatedAtMs)
        PRESET_WORKOUT_ID -> workoutProfile(updatedAtMs)
        else -> null
    }

    /**
     * Context-aware [SmartScrollConfig] tuning tailored to the active hands-free mode.
     */
    fun smartScrollConfigForProfile(profile: AppProfile?): SmartScrollConfig {
        return when (profile?.id) {
            PRESET_COOKING_ID -> SmartScrollConfig(
                enabled = true,
                speedMultiplier = 0.85f,
                smoothingAlpha = 0.22f,
                deadZone = 0.05f,
                invertDirection = false,
                autoReelsSwipeMode = false
            )
            PRESET_READING_ID -> SmartScrollConfig(
                enabled = true,
                speedMultiplier = 0.70f,
                smoothingAlpha = 0.20f,
                deadZone = 0.06f,
                invertDirection = false,
                autoReelsSwipeMode = false
            )
            PRESET_WORKOUT_ID -> SmartScrollConfig(
                enabled = false,
                speedMultiplier = 1.0f,
                smoothingAlpha = 0.25f,
                deadZone = 0.08f,
                invertDirection = false,
                autoReelsSwipeMode = false
            )
            else -> SmartScrollConfig()
        }
    }

    private fun mapping(
        id: String,
        gesture: BuiltInGesture,
        action: ActionConfig,
        cooldownMs: Long,
        profileId: String
    ): GestureMapping = GestureMapping(
        id = id,
        gesture = GestureIdentifier.BuiltIn(gesture),
        action = action,
        enabled = true,
        sensitivity = 1.0f,
        minConfidence = 0.72f,
        cooldownMs = cooldownMs,
        profileId = profileId
    )
}
