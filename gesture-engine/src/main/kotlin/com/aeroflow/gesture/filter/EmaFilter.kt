package com.aeroflow.gesture.filter

import com.aeroflow.core.model.Point3D

/**
 * Exponential Moving Average (EMA) filter for scalar smoothing.
 */
class EmaFilter(alpha: Float = 0.3f) {
    var alpha: Float = alpha.coerceIn(0.01f, 1f)
        set(value) {
            field = value.coerceIn(0.01f, 1f)
        }

    private var initialized = false
    private var current = 0f

    fun filter(value: Float): Float {
        if (!initialized) {
            initialized = true
            current = value
            return value
        }
        current = alpha * value + (1f - alpha) * current
        return current
    }

    fun peek(): Float = current

    fun reset() {
        initialized = false
        current = 0f
    }
}

/**
 * Exponential Moving Average (EMA) filter for 3D points (e.g., smoothed velocity or palm center).
 */
class EmaFilter3D(alpha: Float = 0.3f) {
    private val filterX = EmaFilter(alpha)
    private val filterY = EmaFilter(alpha)
    private val filterZ = EmaFilter(alpha)

    var alpha: Float
        get() = filterX.alpha
        set(value) {
            filterX.alpha = value
            filterY.alpha = value
            filterZ.alpha = value
        }

    fun filter(point: Point3D): Point3D {
        return Point3D(
            x = filterX.filter(point.x),
            y = filterY.filter(point.y),
            z = filterZ.filter(point.z)
        )
    }

    fun filter(x: Float, y: Float, z: Float): Point3D {
        return Point3D(
            x = filterX.filter(x),
            y = filterY.filter(y),
            z = filterZ.filter(z)
        )
    }

    fun reset() {
        filterX.reset()
        filterY.reset()
        filterZ.reset()
    }
}
