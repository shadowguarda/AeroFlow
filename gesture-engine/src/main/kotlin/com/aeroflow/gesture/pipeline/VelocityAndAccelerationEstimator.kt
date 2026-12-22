package com.aeroflow.gesture.pipeline

import com.aeroflow.gesture.filter.EmaFilter
import kotlin.math.sqrt

/**
 * Kinematic estimate emitted by [VelocityAndAccelerationEstimator].
 */
data class KinematicsSample(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val speed: Float = 0f,
    val acceleration: Float = 0f
)

/**
 * Estimates smoothed displacement, velocity, speed, and acceleration for any 2D tracked point
 * (hand palm, fingertip, or head pose coordinates).
 */
class VelocityAndAccelerationEstimator(
    smoothingAlpha: Float = 0.40f
) {
    private val vxFilter = EmaFilter(smoothingAlpha)
    private val vyFilter = EmaFilter(smoothingAlpha)
    private val accelFilter = EmaFilter(smoothingAlpha)

    private var hasPrev = false
    private var prevX = 0f
    private var prevY = 0f
    private var prevSpeed = 0f
    private var prevTsMs = 0L

    fun update(x: Float, y: Float, timestampMs: Long): KinematicsSample {
        if (!hasPrev) {
            hasPrev = true
            prevX = x
            prevY = y
            prevSpeed = 0f
            prevTsMs = timestampMs
            return KinematicsSample()
        }

        val dtSec = ((timestampMs - prevTsMs).coerceAtLeast(1L)) / 1000f
        val dx = x - prevX
        val dy = y - prevY
        val rawVx = dx / dtSec
        val rawVy = dy / dtSec

        val vx = vxFilter.filter(rawVx)
        val vy = vyFilter.filter(rawVy)
        val speed = sqrt(vx * vx + vy * vy)
        val rawAccel = (speed - prevSpeed) / dtSec
        val accel = accelFilter.filter(rawAccel)

        prevX = x
        prevY = y
        prevSpeed = speed
        prevTsMs = timestampMs

        return KinematicsSample(
            dx = dx,
            dy = dy,
            vx = vx,
            vy = vy,
            speed = speed,
            acceleration = accel
        )
    }

    fun reset() {
        hasPrev = false
        prevX = 0f
        prevY = 0f
        prevSpeed = 0f
        prevTsMs = 0L
        vxFilter.reset()
        vyFilter.reset()
        accelFilter.reset()
    }
}
