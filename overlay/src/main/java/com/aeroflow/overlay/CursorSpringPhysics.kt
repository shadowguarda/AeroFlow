/*
 * Adapted from qpst4/XGesture (AGPL-3.0)
 * Sources:
 *  - DockSpring.kt (analytical critically-damped & underdamped spring integrators, rubberBandFold)
 *  - OverlayFloatSpringMotion.kt (SNAP_STIFFNESS = 3000f -> omega ~= 54.8 rad/s reference)
 *  - FloatingPointerTrailSampler.kt (SIMPLE & HIGH_DETAIL trail thresholds, 128-slot cap)
 *  - FloatingPointerBounds.kt (travelFractionFromSpeed, applyDeflectionCurve, pickCursorTravelPx, clamp)
 *  - PointerTapEchoGuard.kt (200 ms echo absorb guard; switched to monotonic nowMs / uptimeMillis)
 * Upstream commit: 4a9e8e16bc5a7e2bea10947d7c7f4f8b860acf8d
 */
package com.aeroflow.overlay

import android.os.SystemClock
import android.view.Choreographer
import android.view.MotionEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Output of a single analytical spring integration step.
 */
data class SpringResult(
    val value: Float,
    val velocity: Float
)

/**
 * Analytical damped harmonic oscillator integrators (frame-rate independent, no Euler blowup).
 */
object DockSpring {
    const val SNAP_STIFFNESS: Float = 3000f
    const val DEFAULT_OMEGA: Float = 54.772255f // sqrt(3000f)

    fun stepCriticallyDamped(
        value: Float,
        velocity: Float,
        target: Float,
        omega: Float,
        dt: Float
    ): SpringResult {
        val safeDt = dt.coerceAtLeast(0f)
        val delta = value - target
        if (abs(delta) < 1e-5f && abs(velocity) < 1e-4f) {
            return SpringResult(target, 0f)
        }
        val decay = exp(-omega * safeDt)
        val coeff = omega * delta + velocity
        val nextValue = (coeff * safeDt + delta) * decay + target
        val nextVelocity = (velocity - coeff * omega * safeDt) * decay
        return SpringResult(nextValue, nextVelocity)
    }

    fun stepUnderdamped(
        value: Float,
        velocity: Float,
        target: Float,
        omega: Float,
        zeta: Float,
        dt: Float
    ): SpringResult {
        val safeZeta = zeta.coerceIn(0.1f, 1.0f)
        if (safeZeta >= 0.999f) {
            return stepCriticallyDamped(value, velocity, target, omega, dt)
        }
        val safeDt = dt.coerceAtLeast(0f)
        val delta = value - target
        if (abs(delta) < 1e-5f && abs(velocity) < 1e-4f) {
            return SpringResult(target, 0f)
        }
        val omegaD = omega * sqrt(1f - safeZeta * safeZeta)
        val decay = exp(-safeZeta * omega * safeDt)
        val b = (safeZeta * omega * delta + velocity) / omegaD
        val sinTerm = sin(omegaD * safeDt)
        val cosTerm = cos(omegaD * safeDt)
        val nextValue = (b * sinTerm + delta * cosTerm) * decay + target
        val nextVelocity = (
            velocity * cosTerm -
                ((omega * omega * delta + safeZeta * omega * velocity) / omegaD) * sinTerm
            ) * decay
        return SpringResult(nextValue, nextVelocity)
    }

    fun rubberBandFold(raw: Float): Float {
        if (raw < 0f) return 0f
        if (raw <= 1f) return raw
        return 1f + 0.045f * (1f - exp(-(raw - 1f) * 2.2f))
    }
}

/**
 * Lightweight pure-Kotlin 1D One-Euro filter for responsive yet jitter-free pointer smoothing.
 */
class OneEuroFilter1D(
    var minCutoff: Float = 1.6f,
    var beta: Float = 0.08f,
    var dCutoff: Float = 1.0f
) {
    private var hasValue: Boolean = false
    private var prevFiltered: Float = 0f
    private var prevDerivative: Float = 0f

    fun reset() {
        hasValue = false
        prevFiltered = 0f
        prevDerivative = 0f
    }

    fun filter(value: Float, dtSeconds: Float): Float {
        val dt = dtSeconds.coerceAtLeast(1e-4f)
        if (!hasValue) {
            hasValue = true
            prevFiltered = value
            prevDerivative = 0f
            return value
        }
        val derivative = (value - prevFiltered) / dt
        val aD = smoothingAlpha(dCutoff, dt)
        val filteredDerivative = prevDerivative + aD * (derivative - prevDerivative)
        prevDerivative = filteredDerivative

        val cutoff = (minCutoff + beta * abs(filteredDerivative)).coerceAtLeast(0.01f)
        val a = smoothingAlpha(cutoff, dt)
        val filtered = prevFiltered + a * (value - prevFiltered)
        prevFiltered = filtered
        return filtered
    }

    private fun smoothingAlpha(cutoffHz: Float, dtSeconds: Float): Float {
        val r = 2f * PI.toFloat() * cutoffHz * dtSeconds
        return r / (r + 1f)
    }
}

/**
 * Pure Kotlin speed/travel/deflection curve helpers adapted from `FloatingPointerBounds.kt`.
 */
object FloatingPointerBounds {
    const val SENSITIVITY_MIN: Float = 0.2f
    const val SENSITIVITY_MAX: Float = 0.75f
    const val DEFAULT_SENSITIVITY_FRACTION: Float = 0.52f
    const val PICK_ACCEL_GAIN: Float = 2f
    const val PICK_ACCEL_ZONE_DEFAULT: Float = 0.5f

    /**
     * Piecewise speed-to-travel mapping that prevents travel from hitting zero at high speed.
     */
    fun travelFractionFromSpeed(speedFraction: Float): Float {
        val speed = speedFraction.coerceIn(0f, 1f)
        return if (speed <= 0.75f) {
            0.95f - speed
        } else {
            0.1f + (1f - speed) * 0.4f
        }
    }

    /**
     * Power deflection curve preserving sign: `sign(n) * |n|^curvePower`.
     */
    fun applyDeflectionCurve(normalized: Float, curvePower: Float): Float {
        val p = curvePower.coerceAtLeast(0.1f)
        return sign(normalized) * abs(normalized).pow(p)
    }

    /**
     * Continuous acceleration zone mapping from `FloatingPointerBounds.kt`.
     */
    fun pickCursorTravelPx(
        delta: Float,
        travelPx: Float,
        screenPx: Float,
        zonePx: Float
    ): Float {
        val safeTravel = travelPx.coerceAtLeast(1f)
        val baseGain = screenPx / safeTravel
        val gain = if (abs(delta) <= zonePx) {
            max(baseGain, PICK_ACCEL_GAIN)
        } else {
            baseGain
        }
        return delta * gain
    }

    fun clamp(x: Float, y: Float, screenWidth: Float, screenHeight: Float): Point2D = Point2D(
        x = x.coerceIn(0f, screenWidth.coerceAtLeast(0f)),
        y = y.coerceIn(0f, screenHeight.coerceAtLeast(0f))
    )
}

enum class TrailDetailMode {
    OFF,
    SIMPLE,
    HIGH_DETAIL
}

data class TrailThresholds(
    val minTimeMs: Long,
    val maxTimeMs: Long,
    val minDistPx: Float,
    val maxDistPx: Float
)

/**
 * Zero-allocation fixed-capacity ring buffer for cursor swipe trails using primitive arrays.
 * Uses the `SIMPLE` & `HIGH_DETAIL` sampling thresholds from `FloatingPointerTrailSampler.kt`.
 */
class TrailRingBuffer(
    val capacity: Int = DEFAULT_CAPACITY
) {
    init {
        require(capacity >= 2) { "TrailRingBuffer capacity must be >= 2" }
    }

    private val xs = FloatArray(capacity)
    private val ys = FloatArray(capacity)
    private val timesMs = LongArray(capacity)

    private var head: Int = 0
    var size: Int = 0
        private set

    fun clear() {
        head = 0
        size = 0
    }

    fun record(
        x: Float,
        y: Float,
        nowMs: Long,
        mode: TrailDetailMode,
        density: Float = 1f
    ) {
        val thresholds = thresholdsFor(mode, density) ?: run {
            clear()
            return
        }
        if (size == 0) {
            pushRaw(x, y, nowMs)
            pushRaw(x, y, nowMs)
            return
        }

        val lastIdx = physicalIndex(size - 1)
        val anchorIdx = if (size >= 2) physicalIndex(size - 2) else lastIdx
        val elapsedMs = nowMs - timesMs[lastIdx]
        val distancePx = hypot(xs[anchorIdx] - xs[lastIdx], ys[anchorIdx] - ys[lastIdx])

        val shouldExtend = elapsedMs <= thresholds.minTimeMs ||
            distancePx <= thresholds.minDistPx ||
            (elapsedMs <= thresholds.maxTimeMs && distancePx <= thresholds.maxDistPx)

        if (shouldExtend) {
            xs[lastIdx] = x
            ys[lastIdx] = y
            timesMs[lastIdx] = nowMs
        } else {
            pushRaw(x, y, nowMs)
        }
    }

    fun pruneOlderThan(cutoffMs: Long) {
        while (size > 0 && timesMs[head] < cutoffMs) {
            head = (head + 1) % capacity
            size--
        }
    }

    fun getX(logicalIndex: Int): Float = xs[physicalIndex(logicalIndex)]

    fun getY(logicalIndex: Int): Float = ys[physicalIndex(logicalIndex)]

    fun getTimeMs(logicalIndex: Int): Long = timesMs[physicalIndex(logicalIndex)]

    private fun pushRaw(x: Float, y: Float, nowMs: Long) {
        if (size < capacity) {
            val writeIdx = (head + size) % capacity
            xs[writeIdx] = x
            ys[writeIdx] = y
            timesMs[writeIdx] = nowMs
            size++
        } else {
            xs[head] = x
            ys[head] = y
            timesMs[head] = nowMs
            head = (head + 1) % capacity
        }
    }

    private fun physicalIndex(logicalIndex: Int): Int {
        return (head + logicalIndex) % capacity
    }

    companion object {
        const val DEFAULT_CAPACITY: Int = 128

        fun thresholdsFor(mode: TrailDetailMode, density: Float): TrailThresholds? {
            val d = density.coerceAtLeast(0.5f)
            return when (mode) {
                TrailDetailMode.OFF -> null
                TrailDetailMode.SIMPLE -> TrailThresholds(
                    minTimeMs = 2L,
                    maxTimeMs = 50L,
                    minDistPx = 3f * d,
                    maxDistPx = 18f * d
                )
                TrailDetailMode.HIGH_DETAIL -> TrailThresholds(
                    minTimeMs = 1L,
                    maxTimeMs = 25L,
                    minDistPx = 1f,
                    maxDistPx = 2f * d
                )
            }
        }
    }
}

/**
 * Absorbs synthetic touch echo events shortly after an Accessibility-injected tap.
 * Adapted from `PointerTapEchoGuard.kt` using monotonic `nowMs` (`SystemClock.uptimeMillis()`).
 */
class PointerTapEchoGuard(
    private val defaultAbsorbMs: Long = DEFAULT_ABSORB_MS,
    private val minSlopPx: Float = MIN_SLOP_PX
) {
    private var armed: Boolean = false
    private var absorbUntilMs: Long = 0L
    private var injectX: Float = 0f
    private var injectY: Float = 0f
    private var echoSlopPx: Float = DEFAULT_ECHO_SLOP_PX

    fun arm(
        rawX: Float,
        rawY: Float,
        echoSlopPx: Float = DEFAULT_ECHO_SLOP_PX,
        durationMs: Long = defaultAbsorbMs,
        nowMs: Long = SystemClock.uptimeMillis()
    ) {
        armed = true
        injectX = rawX
        injectY = rawY
        this.echoSlopPx = echoSlopPx.coerceAtLeast(minSlopPx)
        absorbUntilMs = nowMs + durationMs.coerceAtLeast(0L)
    }

    fun disarm() {
        armed = false
    }

    fun isArmed(nowMs: Long = SystemClock.uptimeMillis()): Boolean {
        if (armed && nowMs > absorbUntilMs) {
            armed = false
        }
        return armed
    }

    fun shouldSwallow(
        rawX: Float,
        rawY: Float,
        isOutside: Boolean,
        nowMs: Long = SystemClock.uptimeMillis()
    ): Boolean {
        if (!armed) return false
        if (nowMs > absorbUntilMs) {
            armed = false
            return false
        }
        if (isOutside) {
            armed = false
            return true
        }
        if (rawX == 0f && rawY == 0f) {
            return false
        }
        return hypot(rawX - injectX, rawY - injectY) <= echoSlopPx
    }

    fun shouldSwallowMotionEvent(
        event: MotionEvent,
        nowMs: Long = SystemClock.uptimeMillis()
    ): Boolean {
        return shouldSwallow(
            rawX = event.rawX,
            rawY = event.rawY,
            isOutside = event.actionMasked == MotionEvent.ACTION_OUTSIDE,
            nowMs = nowMs
        )
    }

    companion object {
        const val DEFAULT_ABSORB_MS: Long = 200L
        const val DEFAULT_ECHO_SLOP_PX: Float = 48f
        const val MIN_SLOP_PX: Float = 8f
    }
}

/**
 * Combined Pro Air Cursor physics engine:
 * - Analytical [DockSpring] critically-damped / underdamped 2D spring-damper
 * - Lightweight 1D [OneEuroFilter1D] smoothing on X and Y
 * - 150 ms pinch-click freeze window to eliminate tap jitter
 * - Primitive zero-allocation [TrailRingBuffer]
 */
class CursorSpringPhysics(
    var omega: Float = DockSpring.DEFAULT_OMEGA,
    var zeta: Float = 1.0f,
    var oneEuroEnabled: Boolean = true,
    var pinchFreezeMs: Long = DEFAULT_PINCH_FREEZE_MS,
    trailCapacity: Int = TrailRingBuffer.DEFAULT_CAPACITY
) {
    private val filterX = OneEuroFilter1D()
    private val filterY = OneEuroFilter1D()

    val trail = TrailRingBuffer(trailCapacity)
    val echoGuard = PointerTapEchoGuard()

    var currentX: Float = 0f
        private set
    var currentY: Float = 0f
        private set
    var velocityX: Float = 0f
        private set
    var velocityY: Float = 0f
        private set
    var targetX: Float = 0f
        private set
    var targetY: Float = 0f
        private set

    private var freezeUntilMs: Long = 0L
    private var lastFilterMs: Long = -1L

    fun snapTo(x: Float, y: Float) {
        currentX = x
        currentY = y
        targetX = x
        targetY = y
        velocityX = 0f
        velocityY = 0f
        filterX.reset()
        filterY.reset()
        lastFilterMs = -1L
        trail.clear()
    }

    fun setTarget(x: Float, y: Float, nowMs: Long) {
        if (isFrozen(nowMs)) return
        if (oneEuroEnabled) {
            val dtSec = if (lastFilterMs >= 0L) {
                ((nowMs - lastFilterMs).coerceIn(1L, 100L)) / 1000f
            } else {
                1f / 60f
            }
            lastFilterMs = nowMs
            targetX = filterX.filter(x, dtSec)
            targetY = filterY.filter(y, dtSec)
        } else {
            targetX = x
            targetY = y
        }
    }

    fun freezeForPinch(nowMs: Long, durationMs: Long = pinchFreezeMs) {
        freezeUntilMs = nowMs + durationMs.coerceAtLeast(0L)
        velocityX = 0f
        velocityY = 0f
    }

    fun isFrozen(nowMs: Long): Boolean = nowMs < freezeUntilMs

    /**
     * Advances the spring integrator by [dtSeconds] (clamped to `[0f, 0.05f]`).
     * Returns `true` if the cursor is still moving or within the pinch-freeze window.
     */
    fun step(
        dtSeconds: Float,
        nowMs: Long,
        trailMode: TrailDetailMode = TrailDetailMode.SIMPLE,
        density: Float = 1f
    ): Boolean {
        val dt = dtSeconds.coerceIn(0f, MAX_DT_SECONDS)
        if (isFrozen(nowMs)) {
            return true
        }
        val resX = if (zeta >= 0.999f) {
            DockSpring.stepCriticallyDamped(currentX, velocityX, targetX, omega, dt)
        } else {
            DockSpring.stepUnderdamped(currentX, velocityX, targetX, omega, zeta, dt)
        }
        val resY = if (zeta >= 0.999f) {
            DockSpring.stepCriticallyDamped(currentY, velocityY, targetY, omega, dt)
        } else {
            DockSpring.stepUnderdamped(currentY, velocityY, targetY, omega, zeta, dt)
        }

        currentX = resX.value
        velocityX = resX.velocity
        currentY = resY.value
        velocityY = resY.velocity

        if (trailMode != TrailDetailMode.OFF) {
            trail.record(currentX, currentY, nowMs, trailMode, density)
            trail.pruneOlderThan(nowMs - TRAIL_MAX_AGE_MS)
        }

        val moving = abs(currentX - targetX) > SETTLE_EPSILON ||
            abs(currentY - targetY) > SETTLE_EPSILON ||
            abs(velocityX) > SETTLE_VEL_EPSILON ||
            abs(velocityY) > SETTLE_VEL_EPSILON
        return moving
    }

    companion object {
        const val DEFAULT_PINCH_FREEZE_MS: Long = 150L
        const val MAX_DT_SECONDS: Float = 0.05f
        const val TRAIL_MAX_AGE_MS: Long = 320L
        private const val SETTLE_EPSILON: Float = 0.15f
        private const val SETTLE_VEL_EPSILON: Float = 0.5f
    }
}

/**
 * VSync-aligned [Choreographer] driver for [CursorSpringPhysics].
 */
class CursorChoreographerDriver(
    private val physics: CursorSpringPhysics,
    var trailMode: TrailDetailMode = TrailDetailMode.SIMPLE,
    var density: Float = 1f,
    private val onFrame: (x: Float, y: Float, isMoving: Boolean) -> Unit
) {
    private var choreographer: Choreographer? = null
    private var lastFrameNanos: Long = 0L

    var isRunning: Boolean = false
        private set

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isRunning) return
            val dtSec = if (lastFrameNanos > 0L) {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f)
                    .coerceIn(0f, CursorSpringPhysics.MAX_DT_SECONDS)
            } else {
                1f / 60f
            }
            lastFrameNanos = frameTimeNanos
            val nowMs = frameTimeNanos / 1_000_000L
            val moving = physics.step(dtSec, nowMs, trailMode, density)
            onFrame(physics.currentX, physics.currentY, moving)
            if (moving && isRunning) {
                choreographer?.postFrameCallback(this)
            } else {
                isRunning = false
                lastFrameNanos = 0L
            }
        }
    }

    fun start() {
        if (isRunning) return
        val instance = choreographer ?: Choreographer.getInstance().also { choreographer = it }
        isRunning = true
        lastFrameNanos = 0L
        instance.postFrameCallback(frameCallback)
    }

    fun stop() {
        isRunning = false
        lastFrameNanos = 0L
        choreographer?.removeFrameCallback(frameCallback)
    }
}
