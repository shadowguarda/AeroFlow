package com.aeroflow.gesture.builtin

import com.aeroflow.core.model.HysteresisState
import com.aeroflow.core.model.Point3D
import kotlin.math.sqrt

/**
 * Output of a single [HysteresisGate.update] transition.
 */
data class HysteresisUpdate(
    val state: HysteresisState,
    val shouldTrigger: Boolean,
    val activeKey: String?
)

/**
 * Enter/exit hysteresis state machine (`IDLE -> ARMED -> TRIGGERED -> COOLDOWN -> IDLE`)
 * preventing pose flicker around the confidence threshold boundary.
 */
class HysteresisGate(
    var enterThreshold: Float = 0.72f,
    var exitThreshold: Float = 0.52f,
    var cooldownMs: Long = 450L
) {
    var state: HysteresisState = HysteresisState.IDLE
        private set

    var activeKey: String? = null
        private set

    private var cooldownUntilMs: Long = 0L

    fun update(
        candidateKey: String?,
        confidence: Float,
        isStable: Boolean,
        timestampMs: Long
    ): HysteresisUpdate {
        when (state) {
            HysteresisState.IDLE -> {
                if (candidateKey != null && confidence >= enterThreshold) {
                    activeKey = candidateKey
                    if (isStable) {
                        state = HysteresisState.TRIGGERED
                        cooldownUntilMs = timestampMs + cooldownMs.coerceAtLeast(0L)
                        return HysteresisUpdate(state, shouldTrigger = true, activeKey = activeKey)
                    } else {
                        state = HysteresisState.ARMED
                        return HysteresisUpdate(state, shouldTrigger = false, activeKey = activeKey)
                    }
                }
                return HysteresisUpdate(HysteresisState.IDLE, shouldTrigger = false, activeKey = null)
            }

            HysteresisState.ARMED -> {
                if (candidateKey == null || candidateKey != activeKey || confidence < exitThreshold) {
                    reset()
                    return HysteresisUpdate(HysteresisState.IDLE, shouldTrigger = false, activeKey = null)
                }
                if (isStable && confidence >= enterThreshold) {
                    state = HysteresisState.TRIGGERED
                    cooldownUntilMs = timestampMs + cooldownMs.coerceAtLeast(0L)
                    return HysteresisUpdate(state, shouldTrigger = true, activeKey = activeKey)
                }
                return HysteresisUpdate(HysteresisState.ARMED, shouldTrigger = false, activeKey = activeKey)
            }

            HysteresisState.TRIGGERED -> {
                if (candidateKey == null || candidateKey != activeKey || confidence < exitThreshold) {
                    if (timestampMs >= cooldownUntilMs) {
                        reset()
                        return HysteresisUpdate(HysteresisState.IDLE, shouldTrigger = false, activeKey = null)
                    }
                    state = HysteresisState.COOLDOWN
                    return HysteresisUpdate(state, shouldTrigger = false, activeKey = activeKey)
                }
                state = HysteresisState.COOLDOWN
                return HysteresisUpdate(state, shouldTrigger = false, activeKey = activeKey)
            }

            HysteresisState.COOLDOWN -> {
                val poseReleased = candidateKey == null || candidateKey != activeKey || confidence < exitThreshold
                if (poseReleased && timestampMs >= cooldownUntilMs) {
                    reset()
                    return HysteresisUpdate(HysteresisState.IDLE, shouldTrigger = false, activeKey = null)
                }
                return HysteresisUpdate(HysteresisState.COOLDOWN, shouldTrigger = false, activeKey = activeKey)
            }
        }
    }

    fun reset() {
        state = HysteresisState.IDLE
        activeKey = null
        cooldownUntilMs = 0L
    }
}

/**
 * Motion-energy gate that rejects micro-jitter before dynamic swipes or flicks are armed.
 */
class MotionEnergyGate(
    var minDisplacement: Float = 0.045f,
    var minMeanEnergy: Float = 0.012f,
    private val windowSize: Int = 5
) {
    private val positions = ArrayDeque<Point3D>(windowSize + 1)

    fun update(palmCenter: Point3D): Boolean {
        positions.addLast(palmCenter)
        while (positions.size > windowSize) {
            positions.removeFirst()
        }
        return hasSufficientEnergy()
    }

    fun hasSufficientEnergy(): Boolean {
        if (positions.size < 2) return false
        val totalDisp = positions.last().distanceTo(positions.first())
        var energySum = 0f
        var prev = positions.first()
        for (i in 1 until positions.size) {
            val curr = positions[i]
            val dx = curr.x - prev.x
            val dy = curr.y - prev.y
            val dz = curr.z - prev.z
            energySum += sqrt(dx * dx + dy * dy + dz * dz)
            prev = curr
        }
        val meanEnergy = energySum / (positions.size - 1)
        return totalDisp >= minDisplacement || meanEnergy >= minMeanEnergy
    }

    fun reset() {
        positions.clear()
    }
}
