package com.aeroflow.gesture.filter

import com.aeroflow.core.model.Point3D
import kotlin.math.PI
import kotlin.math.abs

/**
 * 1D One-Euro adaptive low-pass filter (Casiez et al., CHI 2012).
 * Reduces jitter at low speeds while keeping latency low during fast hand movements.
 */
class OneEuroFilter(
    var minCutoff: Float = 1.2f,
    var beta: Float = 0.04f,
    var dCutoff: Float = 1.0f
) {
    private var hasState = false
    private var lastValue = 0f
    private var lastDerivative = 0f
    private var lastTimestampMs = 0L

    fun filter(value: Float, timestampMs: Long): Float {
        if (!hasState) {
            hasState = true
            lastValue = value
            lastDerivative = 0f
            lastTimestampMs = timestampMs
            return value
        }

        val dtSec = ((timestampMs - lastTimestampMs).coerceAtLeast(1L)) / 1000f
        lastTimestampMs = timestampMs

        val rawDerivative = (value - lastValue) / dtSec
        val aD = smoothingFactor(dtSec, dCutoff)
        val filteredDerivative = exponentialSmoothing(aD, rawDerivative, lastDerivative)
        lastDerivative = filteredDerivative

        val cutoff = (minCutoff + beta * abs(filteredDerivative)).coerceAtLeast(0.01f)
        val a = smoothingFactor(dtSec, cutoff)
        val filteredValue = exponentialSmoothing(a, value, lastValue)
        lastValue = filteredValue
        return filteredValue
    }

    fun reset() {
        hasState = false
        lastValue = 0f
        lastDerivative = 0f
        lastTimestampMs = 0L
    }

    private fun smoothingFactor(dtSec: Float, cutoffHz: Float): Float {
        val r = (2.0 * PI * cutoffHz * dtSec).toFloat()
        return r / (r + 1f)
    }

    private fun exponentialSmoothing(alpha: Float, current: Float, previous: Float): Float {
        return alpha * current + (1f - alpha) * previous
    }
}

/**
 * 3D One-Euro filter applying independent adaptive smoothing per axis with zero per-frame allocations
 * when using [filterInto].
 */
class OneEuroFilter3D(
    minCutoff: Float = 1.2f,
    beta: Float = 0.04f,
    dCutoff: Float = 1.0f
) {
    private val filterX = OneEuroFilter(minCutoff, beta, dCutoff)
    private val filterY = OneEuroFilter(minCutoff, beta, dCutoff)
    private val filterZ = OneEuroFilter(minCutoff, beta, dCutoff)

    var minCutoff: Float
        get() = filterX.minCutoff
        set(value) {
            filterX.minCutoff = value
            filterY.minCutoff = value
            filterZ.minCutoff = value
        }

    var beta: Float
        get() = filterX.beta
        set(value) {
            filterX.beta = value
            filterY.beta = value
            filterZ.beta = value
        }

    var dCutoff: Float
        get() = filterX.dCutoff
        set(value) {
            filterX.dCutoff = value
            filterY.dCutoff = value
            filterZ.dCutoff = value
        }

    fun filter(point: Point3D, timestampMs: Long): Point3D {
        return Point3D(
            x = filterX.filter(point.x, timestampMs),
            y = filterY.filter(point.y, timestampMs),
            z = filterZ.filter(point.z, timestampMs)
        )
    }

    fun filterInto(x: Float, y: Float, z: Float, timestampMs: Long, out: FloatArray, offset: Int = 0) {
        out[offset] = filterX.filter(x, timestampMs)
        out[offset + 1] = filterY.filter(y, timestampMs)
        out[offset + 2] = filterZ.filter(z, timestampMs)
    }

    fun reset() {
        filterX.reset()
        filterY.reset()
        filterZ.reset()
    }
}
