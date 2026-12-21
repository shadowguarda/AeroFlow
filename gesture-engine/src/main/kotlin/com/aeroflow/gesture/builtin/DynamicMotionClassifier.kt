package com.aeroflow.gesture.builtin

import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.Point3D
import com.aeroflow.gesture.features.HandFeatures
import com.aeroflow.gesture.features.PalmOrientation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Classifies dynamic single-hand and two-hand motions from a short sliding window
 * of [HandFeatures] using deterministic velocity, displacement, scale, and geometry rules.
 */
class DynamicMotionClassifier(
    private val maxHistorySize: Int = 24,
    private val maxWindowMs: Long = 1_100L,
    var swipeVelocityThreshold: Float = 0.45f,
    var swipeDistanceThreshold: Float = 0.14f,
    var flickDistanceThreshold: Float = 0.065f,
    var flickVelocityThreshold: Float = 0.55f,
    var holdStillDurationMs: Long = 650L,
    var holdStillMaxDrift: Float = 0.03f,
    var pinchHoldDurationMs: Long = 450L,
    var pushScaleDeltaThreshold: Float = 0.045f
) {
    private data class MotionSample(
        val timestampMs: Long,
        val palmCenter: Point3D,
        val indexTip: Point3D,
        val handScale: Float,
        val thumbMiddleRatio: Float,
        val isPinching: Boolean,
        val palmOrientation: PalmOrientation,
        val palmRollRad: Float
    )

    private val history = ArrayDeque<MotionSample>(maxHistorySize + 1)

    // Pinch hold / release tracking
    private var pinchStartMs: Long = -1L
    private var pinchHoldEmitted: Boolean = false
    private var wasPinching: Boolean = false

    // Two-hand zoom tracking
    private var prevTwoHandDistance: Float = -1f
    private var prevTwoHandTimestampMs: Long = -1L

    // Hold still tracking
    private var holdStartMs: Long = -1L
    private var holdAnchor: Point3D? = null

    fun classify(
        features: HandFeatures,
        secondaryHand: HandFeatures? = null,
        includeExperimental: Boolean = true
    ): List<GestureCandidate> {
        val now = features.timestampMs
        val palmRoll = computePalmRoll(features)

        history.addLast(
            MotionSample(
                timestampMs = now,
                palmCenter = features.palmCenter,
                indexTip = features.indexTip,
                handScale = features.handScale,
                thumbMiddleRatio = features.thumbMiddleRatio,
                isPinching = features.isPinching,
                palmOrientation = features.palmOrientation,
                palmRollRad = palmRoll
            )
        )
        while (history.size > maxHistorySize || (history.isNotEmpty() && now - history.first().timestampMs > maxWindowMs)) {
            history.removeFirst()
        }

        val candidates = ArrayList<GestureCandidate>(4)

        // 1. Two-hand zoom gestures (when 2 hands present).
        if (includeExperimental && secondaryHand != null) {
            detectTwoHandZoom(features, secondaryHand)?.let { candidates.add(it) }
        } else {
            prevTwoHandDistance = -1f
            prevTwoHandTimestampMs = -1L
        }

        // 2. Pinch lifecycle: double pinch, pinch hold, pinch release.
        if (includeExperimental) {
            if (features.doublePinchTriggered) {
                candidates.add(GestureCandidate(BuiltInGesture.DOUBLE_PINCH, 0.88f))
            }
            detectPinchLifecycle(features)?.let { candidates.add(it) }
        }

        // 3. Snap-like pose / motion (experimental: rapid thumb-middle separation after close contact).
        if (includeExperimental) {
            detectAirSnap()?.let { candidates.add(it) }
        }

        // 4. Swipe & quick flick detection from recent sliding window.
        detectSwipeOrFlick()?.let { candidates.add(it) }

        // 5. Wave detection (multiple horizontal direction reversals).
        detectWave()?.let { candidates.add(it) }

        // 6. Push forward / pull back (rapid hand scale delta).
        detectPushPull()?.let { candidates.add(it) }

        // 7. Circular motion on index fingertip trajectory.
        detectCircle()?.let { candidates.add(it) }

        // 8. Hold stationary dwell detection.
        detectHoldStill(features)?.let { candidates.add(it) }

        return candidates
    }

    /**
     * Computes instantaneous two-finger scroll delta (y-axis) when index & middle are extended.
     */
    fun computeTwoFingerScrollDelta(features: HandFeatures): Float {
        val f = features.fingerStates
        if (!f.indexExtended || !f.middleExtended || f.ringExtended || f.pinkyExtended) return 0f
        if (history.size < 2) return 0f
        val prev = history[history.size - 2]
        val curr = history.last()
        return curr.palmCenter.y - prev.palmCenter.y
    }

    /**
     * Computes palm roll angle change (radians) relative to the previous frame.
     */
    fun computeHandRotationDeltaRad(): Float {
        if (history.size < 2) return 0f
        val prev = history[history.size - 2].palmRollRad
        val curr = history.last().palmRollRad
        return normalizeAngle(curr - prev)
    }

    /**
     * Returns true if the palm orientation flipped between FACING_CAMERA and FACING_AWAY recently.
     */
    fun detectPalmFlip(): Boolean {
        if (history.size < 3) return false
        val start = history.first().palmOrientation
        val end = history.last().palmOrientation
        return (start == PalmOrientation.FACING_CAMERA && end == PalmOrientation.FACING_AWAY) ||
            (start == PalmOrientation.FACING_AWAY && end == PalmOrientation.FACING_CAMERA)
    }

    fun reset() {
        history.clear()
        pinchStartMs = -1L
        pinchHoldEmitted = false
        wasPinching = false
        prevTwoHandDistance = -1f
        prevTwoHandTimestampMs = -1L
        holdStartMs = -1L
        holdAnchor = null
    }

    private fun detectSwipeOrFlick(): GestureCandidate? {
        if (history.size < 3) return null
        val end = history.last()
        // Evaluate over a short burst (~100-350ms) ending at current frame.
        var start: MotionSample? = null
        for (i in history.size - 2 downTo 0) {
            val s = history[i]
            val dt = end.timestampMs - s.timestampMs
            if (dt in 80L..380L) {
                start = s
            }
            if (dt > 380L) break
        }
        val base = start ?: return null
        val dtSec = ((end.timestampMs - base.timestampMs).coerceAtLeast(1L)) / 1000f
        val dx = end.palmCenter.x - base.palmCenter.x
        val dy = end.palmCenter.y - base.palmCenter.y
        val absDx = abs(dx)
        val absDy = abs(dy)
        val vx = dx / dtSec
        val vy = dy / dtSec

        // Horizontal dominant motion.
        if (absDx > absDy * 1.35f) {
            val speed = abs(vx)
            if (absDx >= swipeDistanceThreshold && speed >= swipeVelocityThreshold) {
                val conf = (0.74f + ((speed - swipeVelocityThreshold) / 1.5f)).coerceIn(0.74f, 0.96f)
                val gesture = if (dx < 0f) BuiltInGesture.SWIPE_LEFT else BuiltInGesture.SWIPE_RIGHT
                return GestureCandidate(
                    gesture,
                    conf,
                    mapOf("dx" to "%.3f".format(dx), "vx" to "%.2f".format(vx))
                )
            }
            return null
        }

        // Vertical dominant motion.
        if (absDy > absDx * 1.35f) {
            val speed = abs(vy)
            if (absDy >= swipeDistanceThreshold && speed >= swipeVelocityThreshold) {
                val conf = (0.74f + ((speed - swipeVelocityThreshold) / 1.5f)).coerceIn(0.74f, 0.96f)
                val gesture = if (dy < 0f) BuiltInGesture.SWIPE_UP else BuiltInGesture.SWIPE_DOWN
                return GestureCandidate(
                    gesture,
                    conf,
                    mapOf("dy" to "%.3f".format(dy), "vy" to "%.2f".format(vy))
                )
            }
            if (absDy >= flickDistanceThreshold && speed >= flickVelocityThreshold && (end.timestampMs - base.timestampMs) <= 240L) {
                val conf = (0.73f + ((speed - flickVelocityThreshold) / 1.5f)).coerceIn(0.73f, 0.92f)
                val gesture = if (dy < 0f) BuiltInGesture.AIR_FLICK_UP else BuiltInGesture.AIR_FLICK_DOWN
                return GestureCandidate(gesture, conf, mapOf("dy" to "%.3f".format(dy)))
            }
        }
        return null
    }

    private fun detectWave(): GestureCandidate? {
        if (history.size < 6) return null
        val minStep = 0.025f
        var reversals = 0
        var lastDir = 0
        var totalAbsX = 0f

        for (i in 1 until history.size) {
            val dx = history[i].palmCenter.x - history[i - 1].palmCenter.x
            totalAbsX += abs(dx)
            if (abs(dx) < minStep) continue
            val dir = if (dx > 0f) 1 else -1
            if (lastDir != 0 && dir != lastDir) {
                reversals++
            }
            lastDir = dir
        }

        if (reversals >= 2 && totalAbsX >= 0.22f) {
            val conf = (0.74f + reversals * 0.05f).coerceIn(0.74f, 0.95f)
            return GestureCandidate(BuiltInGesture.WAVE, conf, mapOf("reversals" to reversals.toString()))
        }
        return null
    }

    private fun detectPushPull(): GestureCandidate? {
        if (history.size < 4) return null
        val end = history.last()
        var base: MotionSample? = null
        for (i in history.size - 2 downTo 0) {
            val s = history[i]
            val dt = end.timestampMs - s.timestampMs
            if (dt in 120L..500L) {
                base = s
                break
            }
        }
        val start = base ?: return null
        val scaleDelta = end.handScale - start.handScale
        if (abs(scaleDelta) < pushScaleDeltaThreshold) return null

        val conf = (0.72f + (abs(scaleDelta) - pushScaleDeltaThreshold) * 3f).coerceIn(0.72f, 0.94f)
        return if (scaleDelta > 0f) {
            GestureCandidate(BuiltInGesture.PUSH_FORWARD, conf, mapOf("scaleDelta" to "%.3f".format(scaleDelta)))
        } else {
            GestureCandidate(BuiltInGesture.PULL_BACK, conf, mapOf("scaleDelta" to "%.3f".format(scaleDelta)))
        }
    }

    private fun detectCircle(): GestureCandidate? {
        if (history.size < 10) return null
        val n = history.size
        var cx = 0f
        var cy = 0f
        for (s in history) {
            cx += s.indexTip.x
            cy += s.indexTip.y
        }
        cx /= n
        cy /= n

        var totalAngle = 0f
        var minR = Float.MAX_VALUE
        var maxR = 0f
        var prevAngle: Float? = null

        for (s in history) {
            val rx = s.indexTip.x - cx
            val ry = s.indexTip.y - cy
            val r = sqrt(rx * rx + ry * ry)
            if (r < minR) minR = r
            if (r > maxR) maxR = r
            val angle = atan2(ry, rx)
            if (prevAngle != null) {
                totalAngle += normalizeAngle(angle - prevAngle)
            }
            prevAngle = angle
        }

        val avgR = (minR + maxR) * 0.5f
        val circularity = if (maxR > 1e-4f) minR / maxR else 0f
        if (abs(totalAngle) >= (1.65f * PI.toFloat()) && avgR >= 0.045f && circularity >= 0.40f) {
            val conf = (0.74f + circularity * 0.2f).coerceIn(0.74f, 0.95f)
            // In image coordinates (y down), positive angle change is clockwise.
            return if (totalAngle > 0f) {
                GestureCandidate(BuiltInGesture.CIRCLE_CLOCKWISE, conf)
            } else {
                GestureCandidate(BuiltInGesture.CIRCLE_COUNTER_CLOCKWISE, conf)
            }
        }
        return null
    }

    private fun detectHoldStill(features: HandFeatures): GestureCandidate? {
        val anchor = holdAnchor
        if (anchor == null || features.palmCenter.distanceTo(anchor) > holdStillMaxDrift) {
            holdAnchor = features.palmCenter
            holdStartMs = features.timestampMs
            return null
        }
        val elapsed = features.timestampMs - holdStartMs
        if (elapsed >= holdStillDurationMs) {
            return GestureCandidate(BuiltInGesture.HOLD_STILL, 0.85f, mapOf("holdMs" to elapsed.toString()))
        }
        return null
    }

    private fun detectPinchLifecycle(features: HandFeatures): GestureCandidate? {
        val now = features.timestampMs
        if (features.isPinching && !wasPinching) {
            pinchStartMs = now
            pinchHoldEmitted = false
        } else if (features.isPinching && wasPinching) {
            if (!pinchHoldEmitted && pinchStartMs >= 0L && (now - pinchStartMs) >= pinchHoldDurationMs) {
                pinchHoldEmitted = true
                wasPinching = true
                return GestureCandidate(BuiltInGesture.PINCH_HOLD, 0.87f)
            }
        } else if (!features.isPinching && wasPinching) {
            wasPinching = false
            val wasHold = pinchHoldEmitted
            pinchStartMs = -1L
            pinchHoldEmitted = false
            if (wasHold) {
                return GestureCandidate(BuiltInGesture.PINCH_RELEASE, 0.86f)
            }
        }
        wasPinching = features.isPinching
        return null
    }

    private fun detectAirSnap(): GestureCandidate? {
        if (history.size < 4) return null
        val recent = history.last()
        val prev = history[history.size - 3]
        val dt = recent.timestampMs - prev.timestampMs
        if (dt !in 20L..220L) return null
        if (prev.thumbMiddleRatio < 0.32f && recent.thumbMiddleRatio > 0.72f) {
            val delta = recent.thumbMiddleRatio - prev.thumbMiddleRatio
            val conf = (0.72f + delta * 0.25f).coerceIn(0.72f, 0.90f)
            return GestureCandidate(BuiltInGesture.AIR_SNAP, conf, mapOf("experimental" to "true"))
        }
        return null
    }

    private fun detectTwoHandZoom(handA: HandFeatures, handB: HandFeatures): GestureCandidate? {
        val dist = handA.palmCenter.distanceTo(handB.palmCenter)
        val now = max(handA.timestampMs, handB.timestampMs)
        val prevDist = prevTwoHandDistance
        val prevTs = prevTwoHandTimestampMs
        prevTwoHandDistance = dist
        prevTwoHandTimestampMs = now

        if (prevDist < 0f || prevTs < 0L || now <= prevTs) return null
        val delta = dist - prevDist
        if (abs(delta) < 0.03f) return null

        val conf = (0.74f + abs(delta) * 2.5f).coerceIn(0.74f, 0.95f)
        return if (delta > 0f) {
            GestureCandidate(BuiltInGesture.TWO_HAND_ZOOM_IN, conf)
        } else {
            GestureCandidate(BuiltInGesture.TWO_HAND_ZOOM_OUT, conf)
        }
    }

    private fun computePalmRoll(features: HandFeatures): Float {
        val pts = features.normalized.points
        val dx = pts[17].x - pts[5].x
        val dy = pts[17].y - pts[5].y
        return atan2(dy, dx)
    }

    private fun normalizeAngle(angle: Float): Float {
        var a = angle
        val twoPi = (2.0 * PI).toFloat()
        val pi = PI.toFloat()
        while (a > pi) a -= twoPi
        while (a < -pi) a += twoPi
        return a
    }
}
