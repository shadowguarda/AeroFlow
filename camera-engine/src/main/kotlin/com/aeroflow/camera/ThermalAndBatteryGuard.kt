package com.aeroflow.camera

import com.aeroflow.core.model.ThermalGuardState
import com.aeroflow.core.model.TrackingMode

/**
 * Per-frame dispatch plan emitted by [FusionCadenceScheduler].
 */
data class FrameDispatchDecision(
    val runHand: Boolean,
    val runFace: Boolean,
    val runPose: Boolean,
    val secondaryDivisor: Int
)

/**
 * Evaluates device thermal status and battery percentage into a [ThermalGuardState]
 * and maps it to a safe secondary tracker cadence divisor in [TrackingMode.FUSION].
 */
class ThermalAndBatteryGuard(
    private val lowBatteryThresholdPct: Int = DEFAULT_LOW_BATTERY_THRESHOLD_PCT,
    private val enabled: Boolean = true
) {
    /**
     * Classifies the current device thermal & battery condition.
     *
     * Thermal severity takes precedence when throttling is critical; otherwise low battery
     * forces conservative cadence stepping.
     */
    fun evaluate(
        thermalStatus: String,
        batteryPercent: Int,
        isEnabled: Boolean = enabled,
        thresholdPct: Int = lowBatteryThresholdPct
    ): ThermalGuardState {
        if (!isEnabled) return ThermalGuardState.NORMAL

        val normalized = thermalStatus.trim().uppercase()
        return when {
            normalized == "SEVERE" ||
                normalized == "CRITICAL" ||
                normalized == "EMERGENCY" ||
                normalized == "SHUTDOWN" -> ThermalGuardState.THROTTLED

            batteryPercent in 0..thresholdPct.coerceIn(1, 50) -> ThermalGuardState.LOW_BATTERY

            normalized == "LIGHT" || normalized == "MODERATE" -> ThermalGuardState.WARM

            else -> ThermalGuardState.NORMAL
        }
    }

    /**
     * Returns how often secondary trackers (Head/Face) run in [TrackingMode.FUSION].
     * Primary `Hand` always runs every frame (`1`).
     */
    fun secondaryCadenceDivisor(state: ThermalGuardState): Int {
        return when (state) {
            ThermalGuardState.NORMAL -> 2
            ThermalGuardState.WARM -> 3
            ThermalGuardState.THROTTLED -> 4
            ThermalGuardState.LOW_BATTERY -> 4
        }
    }

    companion object {
        const val DEFAULT_LOW_BATTERY_THRESHOLD_PCT = 15
    }
}

/**
 * Pure Kotlin scheduler deciding which on-device MediaPipe model(s) run on each frame.
 * Ensures only active model(s) run, and steps down secondary Head cadence under thermal
 * or battery pressure during [TrackingMode.FUSION].
 */
class FusionCadenceScheduler(
    private val guard: ThermalAndBatteryGuard = ThermalAndBatteryGuard()
) {
    private var frameCounter: Long = 0L

    /**
     * Computes which tracker(s) should execute for the next incoming frame.
     */
    @Synchronized
    fun nextDecision(
        mode: TrackingMode,
        thermalState: ThermalGuardState
    ): FrameDispatchDecision {
        val currentIndex = frameCounter++
        return when (mode) {
            TrackingMode.HAND -> FrameDispatchDecision(
                runHand = true,
                runFace = false,
                runPose = false,
                secondaryDivisor = 1
            )

            TrackingMode.HEAD,
            TrackingMode.FACE_EXPRESSION -> FrameDispatchDecision(
                runHand = false,
                runFace = true,
                runPose = false,
                secondaryDivisor = 1
            )

            TrackingMode.POSE -> FrameDispatchDecision(
                runHand = false,
                runFace = false,
                runPose = true,
                secondaryDivisor = 1
            )

            TrackingMode.FUSION -> {
                val divisor = guard.secondaryCadenceDivisor(thermalState)
                val runSecondary = (currentIndex % divisor.toLong()) == 0L
                FrameDispatchDecision(
                    runHand = true,
                    runFace = runSecondary,
                    runPose = false,
                    secondaryDivisor = divisor
                )
            }
        }
    }

    @Synchronized
    fun reset() {
        frameCounter = 0L
    }
}
