package com.aeroflow.gesture.builtin

import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.FaceBlendshapeState

/**
 * Classifies intentional eye/face expressions from [FaceBlendshapeState]:
 * - `DOUBLE_BLINK` (ignores natural single blinks shorter than [blinkMinRefractoryMs])
 * - `LONG_BLINK`
 * - `WINK_LEFT`, `WINK_RIGHT`
 * - `EYEBROW_RAISE`
 * - `JAW_OPEN_HOLD` (experimental)
 * - `SMILE_HOLD` (experimental)
 */
class FaceExpressionClassifier(
    var blinkCloseThreshold: Float = 0.55f,
    var eyeOpenThreshold: Float = 0.30f,
    var blinkMinRefractoryMs: Long = 220L,
    var doubleBlinkMaxGapMs: Long = 650L,
    var longBlinkDurationMs: Long = 450L,
    var browRaiseThreshold: Float = 0.52f,
    var jawOpenThreshold: Float = 0.55f,
    var smileThreshold: Float = 0.55f,
    var expressionHoldMs: Long = 280L
) {
    private var bothClosedStartMs: Long = -1L
    private var longBlinkEmitted: Boolean = false
    private var lastValidBlinkMs: Long = -1L
    private var lastBlinkEventMs: Long = -1L

    private var browRaiseStartMs: Long = -1L
    private var jawOpenStartMs: Long = -1L
    private var smileStartMs: Long = -1L

    fun classify(
        state: FaceBlendshapeState,
        includeExperimental: Boolean = true
    ): GestureCandidate? {
        val now = state.timestampMs
        val leftClosed = state.leftBlink >= blinkCloseThreshold
        val rightClosed = state.rightBlink >= blinkCloseThreshold
        val leftOpen = state.leftBlink <= eyeOpenThreshold
        val rightOpen = state.rightBlink <= eyeOpenThreshold

        // 1. Both eyes closed -> LONG_BLINK or DOUBLE_BLINK state machine.
        if (leftClosed && rightClosed) {
            if (bothClosedStartMs < 0L) {
                bothClosedStartMs = now
                longBlinkEmitted = false
            }
            val closedMs = (now - bothClosedStartMs).coerceAtLeast(0L)
            if (!longBlinkEmitted && closedMs >= longBlinkDurationMs) {
                longBlinkEmitted = true
                lastValidBlinkMs = -1L // do not count a long blink toward double blink
                return GestureCandidate(
                    BuiltInGesture.LONG_BLINK,
                    confidence = 0.88f,
                    metadata = mapOf("durationMs" to closedMs.toString())
                )
            }
            return null
        }

        // Handle eyes re-opening after a bilateral blink.
        if (bothClosedStartMs >= 0L) {
            val closedMs = (now - bothClosedStartMs).coerceAtLeast(0L)
            val wasLong = longBlinkEmitted
            bothClosedStartMs = -1L
            longBlinkEmitted = false

            if (!wasLong && closedMs in 40L until longBlinkDurationMs) {
                val gapSincePrev = if (lastValidBlinkMs >= 0L) now - lastValidBlinkMs else -1L
                val sinceLastEvent = if (lastBlinkEventMs >= 0L) now - lastBlinkEventMs else Long.MAX_VALUE
                if (gapSincePrev in blinkMinRefractoryMs..doubleBlinkMaxGapMs &&
                    sinceLastEvent >= blinkMinRefractoryMs
                ) {
                    lastValidBlinkMs = -1L
                    lastBlinkEventMs = now
                    return GestureCandidate(
                        BuiltInGesture.DOUBLE_BLINK,
                        confidence = 0.89f,
                        metadata = mapOf("gapMs" to gapSincePrev.toString())
                    )
                }
                // Record first blink; natural single blink alone does NOT emit an event.
                if (gapSincePrev < 0L || gapSincePrev > doubleBlinkMaxGapMs) {
                    lastValidBlinkMs = now
                }
            }
        }

        // 2. Unilateral winks.
        if (leftClosed && rightOpen) {
            return GestureCandidate(BuiltInGesture.WINK_LEFT, 0.84f)
        }
        if (rightClosed && leftOpen) {
            return GestureCandidate(BuiltInGesture.WINK_RIGHT, 0.84f)
        }

        // 3. Eyebrow raise hold.
        val browScore = maxOf(state.browInnerUp, state.browOuterUpLeft, state.browOuterUpRight)
        if (browScore >= browRaiseThreshold) {
            if (browRaiseStartMs < 0L) browRaiseStartMs = now
            if ((now - browRaiseStartMs) >= expressionHoldMs) {
                browRaiseStartMs = now + 200L
                return GestureCandidate(BuiltInGesture.EYEBROW_RAISE, 0.83f)
            }
        } else {
            browRaiseStartMs = -1L
        }

        // 4. Experimental holds: jaw open & smile.
        if (includeExperimental) {
            if (state.jawOpen >= jawOpenThreshold) {
                if (jawOpenStartMs < 0L) jawOpenStartMs = now
                if ((now - jawOpenStartMs) >= expressionHoldMs) {
                    jawOpenStartMs = now + 200L
                    return GestureCandidate(BuiltInGesture.JAW_OPEN_HOLD, 0.80f)
                }
            } else {
                jawOpenStartMs = -1L
            }

            val smileScore = (state.mouthSmileLeft + state.mouthSmileRight) * 0.5f
            if (smileScore >= smileThreshold) {
                if (smileStartMs < 0L) smileStartMs = now
                if ((now - smileStartMs) >= expressionHoldMs) {
                    smileStartMs = now + 200L
                    return GestureCandidate(BuiltInGesture.SMILE_HOLD, 0.80f)
                }
            } else {
                smileStartMs = -1L
            }
        }

        return null
    }

    fun reset() {
        bothClosedStartMs = -1L
        longBlinkEmitted = false
        lastValidBlinkMs = -1L
        lastBlinkEventMs = -1L
        browRaiseStartMs = -1L
        jawOpenStartMs = -1L
        smileStartMs = -1L
    }
}
