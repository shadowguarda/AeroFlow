package com.aeroflow.gesture.pipeline

import com.aeroflow.core.model.FaceBlendshapeState
import com.aeroflow.core.model.SleepGuardState

/**
 * Finite-state machine that auto-pauses gesture tracking when the user's eyes
 * remain closed or when the user is away from the camera for a configurable duration.
 *
 * States:
 * - [SleepGuardState.AWAKE]: Normal active tracking.
 * - [SleepGuardState.EYES_CLOSING]: Both eyes closed past [eyeCloseThreshold], waiting for [eyesClosedTimeoutMs].
 * - [SleepGuardState.AWAY]: No face/user presence detected, waiting for [awayTimeoutMs].
 * - [SleepGuardState.AUTO_PAUSED]: Tracking paused until one-tap [resume] or [reset].
 */
class SleepAwayGuard(
    var enabled: Boolean = true,
    var eyeCloseThreshold: Float = 0.55f,
    var eyeOpenThreshold: Float = 0.30f,
    eyesClosedTimeoutMs: Long = DEFAULT_EYES_CLOSED_TIMEOUT_MS,
    awayTimeoutMs: Long = DEFAULT_AWAY_TIMEOUT_MS
) {
    var eyesClosedTimeoutMs: Long = eyesClosedTimeoutMs.coerceIn(MIN_EYES_CLOSED_TIMEOUT_MS, MAX_EYES_CLOSED_TIMEOUT_MS)
        set(value) {
            field = value.coerceIn(MIN_EYES_CLOSED_TIMEOUT_MS, MAX_EYES_CLOSED_TIMEOUT_MS)
        }

    var awayTimeoutMs: Long = awayTimeoutMs.coerceIn(MIN_AWAY_TIMEOUT_MS, MAX_AWAY_TIMEOUT_MS)
        set(value) {
            field = value.coerceIn(MIN_AWAY_TIMEOUT_MS, MAX_AWAY_TIMEOUT_MS)
        }

    var state: SleepGuardState = SleepGuardState.AWAKE
        private set

    var pauseReason: String? = null
        private set

    private var eyesClosedStartMs: Long = UNSET_MS
    private var awayStartMs: Long = UNSET_MS

    /**
     * Evaluates the current frame's blendshapes and presence flag, returning the updated [SleepGuardState].
     */
    fun update(
        blendshapes: FaceBlendshapeState?,
        facePresent: Boolean,
        timestampMs: Long = blendshapes?.timestampMs ?: System.currentTimeMillis()
    ): SleepGuardState {
        if (!enabled) {
            if (state != SleepGuardState.AWAKE || eyesClosedStartMs != UNSET_MS || awayStartMs != UNSET_MS) {
                reset()
            }
            return SleepGuardState.AWAKE
        }

        if (state == SleepGuardState.AUTO_PAUSED) {
            return SleepGuardState.AUTO_PAUSED
        }

        // 1. Handle user absence timer.
        if (!facePresent) {
            eyesClosedStartMs = UNSET_MS
            if (awayStartMs == UNSET_MS) {
                awayStartMs = timestampMs
            }
            val elapsedAway = (timestampMs - awayStartMs).coerceAtLeast(0L)
            if (elapsedAway >= awayTimeoutMs) {
                state = SleepGuardState.AUTO_PAUSED
                pauseReason = REASON_AWAY
            } else {
                state = SleepGuardState.AWAY
                pauseReason = null
            }
            return state
        }

        // User is present again -> clear away timer.
        awayStartMs = UNSET_MS

        // 2. Handle bilateral eye-closure timer when blendshapes are available.
        if (blendshapes != null) {
            val bothClosed = blendshapes.leftBlink >= eyeCloseThreshold &&
                blendshapes.rightBlink >= eyeCloseThreshold
            val eyesOpen = blendshapes.leftBlink <= eyeOpenThreshold ||
                blendshapes.rightBlink <= eyeOpenThreshold

            when {
                bothClosed -> {
                    if (eyesClosedStartMs == UNSET_MS) {
                        eyesClosedStartMs = timestampMs
                    }
                    val elapsedClosed = (timestampMs - eyesClosedStartMs).coerceAtLeast(0L)
                    if (elapsedClosed >= eyesClosedTimeoutMs) {
                        state = SleepGuardState.AUTO_PAUSED
                        pauseReason = REASON_EYES_CLOSED
                    } else {
                        state = SleepGuardState.EYES_CLOSING
                        pauseReason = null
                    }
                    return state
                }

                eyesOpen -> {
                    eyesClosedStartMs = UNSET_MS
                    state = SleepGuardState.AWAKE
                    pauseReason = null
                    return state
                }

                else -> {
                    // Hysteresis band: keep timing if already closing, otherwise remain awake.
                    if (eyesClosedStartMs != UNSET_MS) {
                        val elapsedClosed = (timestampMs - eyesClosedStartMs).coerceAtLeast(0L)
                        if (elapsedClosed >= eyesClosedTimeoutMs) {
                            state = SleepGuardState.AUTO_PAUSED
                            pauseReason = REASON_EYES_CLOSED
                        } else {
                            state = SleepGuardState.EYES_CLOSING
                        }
                        return state
                    }
                }
            }
        } else {
            eyesClosedStartMs = UNSET_MS
        }

        state = SleepGuardState.AWAKE
        pauseReason = null
        return state
    }

    /**
     * One-tap resume from [SleepGuardState.AUTO_PAUSED] back to [SleepGuardState.AWAKE],
     * clearing all pending sleep/away timers.
     */
    fun resume(nowMs: Long = System.currentTimeMillis()): SleepGuardState {
        eyesClosedStartMs = UNSET_MS
        awayStartMs = UNSET_MS
        state = SleepGuardState.AWAKE
        pauseReason = null
        return state
    }

    /**
     * Clears all internal FSM state and timers.
     */
    fun reset() {
        eyesClosedStartMs = UNSET_MS
        awayStartMs = UNSET_MS
        state = SleepGuardState.AWAKE
        pauseReason = null
    }

    companion object {
        const val MIN_EYES_CLOSED_TIMEOUT_MS = 4_000L
        const val MAX_EYES_CLOSED_TIMEOUT_MS = 15_000L
        const val DEFAULT_EYES_CLOSED_TIMEOUT_MS = 6_000L

        const val MIN_AWAY_TIMEOUT_MS = 2_000L
        const val MAX_AWAY_TIMEOUT_MS = 30_000L
        const val DEFAULT_AWAY_TIMEOUT_MS = 5_000L

        const val REASON_EYES_CLOSED = "Eyes closed continuously"
        const val REASON_AWAY = "User away from camera"

        private const val UNSET_MS = -1L
    }
}
