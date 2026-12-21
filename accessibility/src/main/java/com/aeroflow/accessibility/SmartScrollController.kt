package com.aeroflow.accessibility

import com.aeroflow.core.model.SmartScrollConfig
import com.aeroflow.core.util.AeroResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToLong

enum class ScrollDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT
}

data class SmartScrollState(
    val active: Boolean = false,
    val direction: ScrollDirection = ScrollDirection.DOWN,
    val intervalMs: Long = SmartScrollController.DEFAULT_BASE_INTERVAL_MS,
    val distanceFraction: Float = SmartScrollController.DEFAULT_BASE_DISTANCE_FRACTION,
    val durationMs: Long = SmartScrollController.DEFAULT_BASE_DURATION_MS
)

/**
 * Controls continuous / wave / gesture-driven scrolling with per-app [SmartScrollConfig] tuning,
 * adjustable interval and distance, direction inversion, and auto-stop on hand loss or release.
 */
class SmartScrollController(
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(SmartScrollState())
    val state: StateFlow<SmartScrollState> = _state.asStateFlow()

    @Volatile
    private var config: SmartScrollConfig = SmartScrollConfig()

    private var scrollJob: Job? = null

    fun updateConfig(newConfig: SmartScrollConfig) {
        config = newConfig
        val current = _state.value
        _state.value = current.copy(
            intervalMs = computeIntervalMs(DEFAULT_BASE_INTERVAL_MS, newConfig.speedMultiplier),
            distanceFraction = computeDistanceFraction(DEFAULT_BASE_DISTANCE_FRACTION, newConfig.speedMultiplier),
            durationMs = computeDurationMs(DEFAULT_BASE_DURATION_MS, newConfig.speedMultiplier)
        )
    }

    fun getConfig(): SmartScrollConfig = config

    fun start(
        requestedDirection: ScrollDirection,
        baseIntervalMs: Long = DEFAULT_BASE_INTERVAL_MS,
        baseDistanceFraction: Float = DEFAULT_BASE_DISTANCE_FRACTION,
        onScrollStep: suspend (direction: ScrollDirection, distanceFraction: Float, durationMs: Long) -> AeroResult<Unit>
    ) {
        val activeConfig = config
        if (!activeConfig.enabled) {
            stop()
            return
        }

        val effectiveDirection = resolveDirection(requestedDirection, activeConfig.invertDirection)
        val intervalMs = computeIntervalMs(baseIntervalMs, activeConfig.speedMultiplier)
        val distanceFraction = computeDistanceFraction(baseDistanceFraction, activeConfig.speedMultiplier)
        val durationMs = computeDurationMs(DEFAULT_BASE_DURATION_MS, activeConfig.speedMultiplier)

        scrollJob?.cancel()
        _state.value = SmartScrollState(
            active = true,
            direction = effectiveDirection,
            intervalMs = intervalMs,
            distanceFraction = distanceFraction,
            durationMs = durationMs
        )

        scrollJob = scope.launch {
            while (isActive && _state.value.active) {
                val result = onScrollStep(effectiveDirection, distanceFraction, durationMs)
                if (result.isError) {
                    stop()
                    break
                }
                delay(intervalMs)
            }
        }
    }

    fun stop() {
        scrollJob?.cancel()
        scrollJob = null
        if (_state.value.active) {
            _state.value = _state.value.copy(active = false)
        }
    }

    fun onHandLost() {
        stop()
    }

    fun onRelease() {
        stop()
    }

    companion object {
        const val DEFAULT_BASE_INTERVAL_MS = 650L
        const val DEFAULT_BASE_DISTANCE_FRACTION = 0.36f
        const val DEFAULT_BASE_DURATION_MS = 280L

        const val MIN_INTERVAL_MS = 180L
        const val MAX_INTERVAL_MS = 2000L
        const val MIN_DISTANCE_FRACTION = 0.12f
        const val MAX_DISTANCE_FRACTION = 0.85f
        const val MIN_DURATION_MS = 120L
        const val MAX_DURATION_MS = 700L

        fun resolveDirection(requested: ScrollDirection, invertDirection: Boolean): ScrollDirection {
            if (!invertDirection) return requested
            return when (requested) {
                ScrollDirection.UP -> ScrollDirection.DOWN
                ScrollDirection.DOWN -> ScrollDirection.UP
                ScrollDirection.LEFT -> ScrollDirection.RIGHT
                ScrollDirection.RIGHT -> ScrollDirection.LEFT
            }
        }

        fun computeIntervalMs(
            baseIntervalMs: Long,
            speedMultiplier: Float,
            minMs: Long = MIN_INTERVAL_MS,
            maxMs: Long = MAX_INTERVAL_MS
        ): Long {
            val safeSpeed = speedMultiplier.coerceIn(0.25f, 4.0f)
            return (baseIntervalMs / safeSpeed).roundToLong().coerceIn(minMs, maxMs)
        }

        fun computeDistanceFraction(
            baseFraction: Float,
            speedMultiplier: Float,
            minFraction: Float = MIN_DISTANCE_FRACTION,
            maxFraction: Float = MAX_DISTANCE_FRACTION
        ): Float {
            val safeSpeed = speedMultiplier.coerceIn(0.25f, 4.0f)
            // Moderate scaling so higher speed increases stroke length without overshooting screen.
            val scaled = baseFraction * (0.6f + 0.4f * safeSpeed)
            return scaled.coerceIn(minFraction, maxFraction)
        }

        fun computeDurationMs(
            baseDurationMs: Long,
            speedMultiplier: Float,
            minMs: Long = MIN_DURATION_MS,
            maxMs: Long = MAX_DURATION_MS
        ): Long {
            val safeSpeed = speedMultiplier.coerceIn(0.25f, 4.0f)
            return (baseDurationMs / (0.7f + 0.3f * safeSpeed)).roundToLong().coerceIn(minMs, maxMs)
        }

        fun shouldScrollForDelta(normalizedDelta: Float, deadZone: Float): Boolean {
            return abs(normalizedDelta) >= deadZone.coerceAtLeast(0f)
        }
    }
}
