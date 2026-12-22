package com.aeroflow.accessibility

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.KeyEvent
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.SmartScrollConfig
import com.aeroflow.core.ports.ActionDispatcherPort
import com.aeroflow.core.util.AeroResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Executes all [ActionType] commands from `:core` using [AeroFlowAccessibilityService],
 * [AudioManager], [Settings.System], and an optional overlay Air Mouse callback.
 */
class AeroFlowActionDispatcher(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val onAirMouseMove: ((xNormalized: Float, yNormalized: Float) -> Unit)? = null,
    private val cursorPositionProvider: (() -> Pair<Float, Float>)? = null,
    private val onStatusMessage: ((String) -> Unit)? = null,
    private val serviceProvider: () -> AeroFlowAccessibilityService? = { ServiceBridge.getService() },
    private val mediaSessionController: MediaSessionController? = null,
    private val mediaSeekStepSecondsProvider: () -> Int = { 10 },
    private val onOpenRingLauncher: (() -> Unit)? = null,
    private val onOpenQuickTools: (() -> Unit)? = null,
    private val onToggleAirMouse: (() -> Unit)? = null,
    private val onSleepGuardResume: (() -> Unit)? = null
) : ActionDispatcherPort {

    override val isServiceConnected: StateFlow<Boolean> = ServiceBridge.isConnected
    override val activePackageName: StateFlow<String> = ServiceBridge.activePackageName

    val smartScrollController = SmartScrollController(scope)

    @Volatile
    private var lastCursorX: Float = 0.5f

    @Volatile
    private var lastCursorY: Float = 0.5f

    fun updateSmartScrollConfig(config: SmartScrollConfig) {
        smartScrollController.updateConfig(config)
    }

    fun stopContinuousScroll() {
        smartScrollController.stop()
    }

    fun onHandLost() {
        smartScrollController.onHandLost()
    }

    override fun canDispatchActions(): Boolean = serviceProvider() != null

    override suspend fun dispatch(action: ActionConfig): AeroResult<Unit> {
        return when (action.actionType) {
            // Navigation
            ActionType.BACK -> withService { it.performBack() }
            ActionType.HOME -> withService { it.performHome() }
            ActionType.RECENTS -> withService { it.performRecents() }
            ActionType.NOTIFICATIONS -> withService { it.performNotifications() }
            ActionType.QUICK_SETTINGS -> withService { it.performQuickSettings() }
            ActionType.SCREENSHOT -> withService { it.performScreenshot() }

            // Scrolling
            ActionType.SCROLL_UP -> withService {
                it.performScroll(
                    direction = ScrollDirection.UP,
                    distanceFraction = (0.50f * action.intensity).coerceIn(0.15f, 0.85f),
                    durationMs = action.durationMs
                )
            }
            ActionType.SCROLL_DOWN -> withService {
                it.performScroll(
                    direction = ScrollDirection.DOWN,
                    distanceFraction = (0.50f * action.intensity).coerceIn(0.15f, 0.85f),
                    durationMs = action.durationMs
                )
            }
            ActionType.SCROLL_LEFT -> withService {
                it.performScroll(
                    direction = ScrollDirection.LEFT,
                    distanceFraction = (0.50f * action.intensity).coerceIn(0.15f, 0.85f),
                    durationMs = action.durationMs
                )
            }
            ActionType.SCROLL_RIGHT -> withService {
                it.performScroll(
                    direction = ScrollDirection.RIGHT,
                    distanceFraction = (0.50f * action.intensity).coerceIn(0.15f, 0.85f),
                    durationMs = action.durationMs
                )
            }
            ActionType.CONTINUOUS_SCROLL -> handleContinuousScroll(action)
            ActionType.SMOOTH_SCROLL -> {
                val dir = parseDirection(action.extras["direction"], ScrollDirection.DOWN)
                withService {
                    it.performSmoothScroll(
                        direction = dir,
                        distanceFraction = (0.30f * action.intensity).coerceIn(0.12f, 0.70f),
                        durationMs = action.durationMs.coerceAtLeast(300L)
                    )
                }
            }
            ActionType.PAGE_SCROLL -> {
                val dir = parseDirection(action.extras["direction"], ScrollDirection.DOWN)
                withService {
                    it.performPageScroll(
                        direction = dir,
                        distanceFraction = (0.78f * action.intensity).coerceIn(0.40f, 0.85f),
                        durationMs = action.durationMs
                    )
                }
            }
            ActionType.REELS_SHORTS_SWIPE_NEXT -> withService {
                it.performReelsSwipe(next = true, durationMs = action.durationMs.coerceIn(120L, 350L))
            }
            ActionType.REELS_SHORTS_SWIPE_PREV -> withService {
                it.performReelsSwipe(next = false, durationMs = action.durationMs.coerceIn(120L, 350L))
            }

            // Interaction
            ActionType.SINGLE_TAP -> {
                val (nx, ny) = resolveTargetNormalized(action)
                withService {
                    val (x, y) = it.normalizedToPx(nx, ny)
                    it.performTap(x, y)
                }
            }
            ActionType.DOUBLE_TAP -> {
                val (nx, ny) = resolveTargetNormalized(action)
                withService {
                    val (x, y) = it.normalizedToPx(nx, ny)
                    it.performDoubleTap(x, y)
                }
            }
            ActionType.LONG_PRESS -> {
                val (nx, ny) = resolveTargetNormalized(action)
                withService {
                    val (x, y) = it.normalizedToPx(nx, ny)
                    it.performLongPress(x, y, action.durationMs.coerceAtLeast(500L))
                }
            }
            ActionType.SWIPE -> {
                val startX = action.extras["startX"]?.toFloatOrNull() ?: 0.5f
                val startY = action.extras["startY"]?.toFloatOrNull() ?: 0.72f
                val endX = action.xNormalized ?: action.extras["endX"]?.toFloatOrNull() ?: 0.5f
                val endY = action.yNormalized ?: action.extras["endY"]?.toFloatOrNull() ?: 0.28f
                withService {
                    val (sx, sy) = it.normalizedToPx(startX, startY)
                    val (ex, ey) = it.normalizedToPx(endX, endY)
                    it.performSwipe(sx, sy, ex, ey, action.durationMs)
                }
            }
            ActionType.DRAG -> {
                val startX = action.extras["startX"]?.toFloatOrNull() ?: lastCursorX
                val startY = action.extras["startY"]?.toFloatOrNull() ?: lastCursorY
                val endX = action.xNormalized ?: action.extras["endX"]?.toFloatOrNull() ?: startX
                val endY = action.yNormalized ?: action.extras["endY"]?.toFloatOrNull() ?: startY
                performDrag(startX, startY, endX, endY, action.durationMs)
            }
            ActionType.RELEASE -> {
                smartScrollController.onRelease()
                val (nx, ny) = resolveTargetNormalized(action)
                withService {
                    val (x, y) = it.normalizedToPx(nx, ny)
                    it.releaseHold(x, y)
                }
            }
            ActionType.AIR_MOUSE_MOVE -> {
                val (nx, ny) = resolveTargetNormalized(action)
                moveAirMouse(nx, ny)
            }
            ActionType.PINCH_CLICK -> {
                val (nx, ny) = resolveTargetNormalized(action)
                performPinchClick(nx, ny)
            }

            // Media & System
            ActionType.MEDIA_PLAY_PAUSE -> {
                if (mediaSessionController != null) {
                    val ok = mediaSessionController.playPause()
                    if (ok) AeroResult.Success(Unit) else sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                } else {
                    sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                }
            }
            ActionType.MEDIA_NEXT -> {
                if (mediaSessionController != null) {
                    val ok = mediaSessionController.next()
                    if (ok) AeroResult.Success(Unit) else sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                } else {
                    sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                }
            }
            ActionType.MEDIA_PREV -> {
                if (mediaSessionController != null) {
                    val ok = mediaSessionController.previous()
                    if (ok) AeroResult.Success(Unit) else sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                } else {
                    sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                }
            }
            ActionType.MEDIA_SEEK_FORWARD -> {
                val seconds = action.extras["seconds"]?.toIntOrNull()
                    ?.coerceIn(5, 30) ?: mediaSeekStepSecondsProvider().coerceIn(5, 30)
                if (mediaSessionController != null && mediaSessionController.seekBySeconds(seconds)) {
                    AeroResult.Success(Unit)
                } else {
                    sendMediaKey(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
                }
            }
            ActionType.MEDIA_SEEK_BACKWARD -> {
                val seconds = action.extras["seconds"]?.toIntOrNull()
                    ?.coerceIn(5, 30) ?: mediaSeekStepSecondsProvider().coerceIn(5, 30)
                if (mediaSessionController != null && mediaSessionController.seekBySeconds(-seconds)) {
                    AeroResult.Success(Unit)
                } else {
                    sendMediaKey(KeyEvent.KEYCODE_MEDIA_REWIND)
                }
            }
            ActionType.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
            ActionType.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
            ActionType.VOLUME_MUTE -> adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE)
            ActionType.BRIGHTNESS_UP -> adjustBrightness(deltaSteps = (25f * action.intensity).roundToInt())
            ActionType.BRIGHTNESS_DOWN -> adjustBrightness(deltaSteps = -(25f * action.intensity).roundToInt())

            // Phase 4 Overlay & Guard Actions
            ActionType.OPEN_RING_LAUNCHER -> {
                onOpenRingLauncher?.invoke()
                AeroResult.Success(Unit)
            }
            ActionType.OPEN_QUICK_TOOLS -> {
                onOpenQuickTools?.invoke()
                AeroResult.Success(Unit)
            }
            ActionType.TOGGLE_AIR_MOUSE -> {
                onToggleAirMouse?.invoke()
                AeroResult.Success(Unit)
            }
            ActionType.SLEEP_GUARD_RESUME -> {
                onSleepGuardResume?.invoke()
                AeroResult.Success(Unit)
            }

            // No-op
            ActionType.NONE -> AeroResult.Success(Unit)
        }
    }

    override suspend fun moveAirMouse(xNormalized: Float, yNormalized: Float): AeroResult<Unit> {
        val clampedX = xNormalized.coerceIn(0f, 1f)
        val clampedY = yNormalized.coerceIn(0f, 1f)
        lastCursorX = clampedX
        lastCursorY = clampedY
        onAirMouseMove?.invoke(clampedX, clampedY)
        return AeroResult.Success(Unit)
    }

    override suspend fun performPinchClick(xNormalized: Float, yNormalized: Float): AeroResult<Unit> {
        val targetX = xNormalized.coerceIn(0f, 1f)
        val targetY = yNormalized.coerceIn(0f, 1f)
        lastCursorX = targetX
        lastCursorY = targetY
        return withService {
            val (x, y) = it.normalizedToPx(targetX, targetY)
            it.performTap(x, y)
        }
    }

    override suspend fun performDrag(
        startXNormalized: Float,
        startYNormalized: Float,
        endXNormalized: Float,
        endYNormalized: Float,
        durationMs: Long
    ): AeroResult<Unit> {
        val clampedEndX = endXNormalized.coerceIn(0f, 1f)
        val clampedEndY = endYNormalized.coerceIn(0f, 1f)
        lastCursorX = clampedEndX
        lastCursorY = clampedEndY
        return withService {
            val (sx, sy) = it.normalizedToPx(startXNormalized, startYNormalized)
            val (ex, ey) = it.normalizedToPx(clampedEndX, clampedEndY)
            it.performDrag(sx, sy, ex, ey, durationMs)
        }
    }

    private fun handleContinuousScroll(action: ActionConfig): AeroResult<Unit> {
        val mode = action.extras["mode"]?.lowercase()
        if (mode == "stop") {
            smartScrollController.stop()
            return AeroResult.Success(Unit)
        }

        val service = serviceProvider()
            ?: return AeroResult.Error("Accessibility Service is not connected.")

        val direction = parseDirection(action.extras["direction"], ScrollDirection.DOWN)
        if (mode == "toggle" && smartScrollController.state.value.active) {
            smartScrollController.stop()
            return AeroResult.Success(Unit)
        }

        val baseDistance = (0.36f * action.intensity).coerceIn(0.15f, 0.80f)
        val baseInterval = action.extras["intervalMs"]?.toLongOrNull()
            ?: SmartScrollController.DEFAULT_BASE_INTERVAL_MS

        smartScrollController.start(
            requestedDirection = direction,
            baseIntervalMs = baseInterval,
            baseDistanceFraction = baseDistance
        ) { effectiveDirection, distanceFraction, durationMs ->
            val currentService = serviceProvider()
                ?: return@start AeroResult.Error("Accessibility Service disconnected.")
            currentService.performScroll(effectiveDirection, distanceFraction, durationMs)
        }
        return AeroResult.Success(Unit)
    }

    private fun resolveTargetNormalized(action: ActionConfig): Pair<Float, Float> {
        val providedX = action.xNormalized
        val providedY = action.yNormalized
        if (providedX != null && providedY != null) {
            return providedX.coerceIn(0f, 1f) to providedY.coerceIn(0f, 1f)
        }
        val cursor = cursorPositionProvider?.invoke()
        val x = (providedX ?: cursor?.first ?: lastCursorX).coerceIn(0f, 1f)
        val y = (providedY ?: cursor?.second ?: lastCursorY).coerceIn(0f, 1f)
        return x to y
    }

    private suspend fun withService(
        block: suspend (AeroFlowAccessibilityService) -> AeroResult<Unit>
    ): AeroResult<Unit> {
        val service = serviceProvider()
            ?: return AeroResult.Error("Accessibility Service is not enabled or connected.")
        return block(service)
    }

    private fun sendMediaKey(keyCode: Int): AeroResult<Unit> {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return AeroResult.Error("AudioManager unavailable.")
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            AeroResult.Success(Unit)
        } catch (t: Throwable) {
            AeroResult.Error("Failed to dispatch media key: ${t.message}", t)
        }
    }

    private fun adjustVolume(direction: Int): AeroResult<Unit> {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return AeroResult.Error("AudioManager unavailable.")
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
            AeroResult.Success(Unit)
        } catch (t: Throwable) {
            AeroResult.Error("Failed to adjust volume: ${t.message}", t)
        }
    }

    private fun adjustBrightness(deltaSteps: Int): AeroResult<Unit> {
        if (!Settings.System.canWrite(context)) {
            val message = "Grant 'Modify system settings' (WRITE_SETTINGS) permission to adjust brightness."
            onStatusMessage?.invoke(message)
            return AeroResult.Error(message)
        }

        return try {
            val resolver = context.contentResolver
            val current = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val updated = (current + deltaSteps).coerceIn(0, 255)
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, updated)
            AeroResult.Success(Unit)
        } catch (t: Throwable) {
            AeroResult.Error("Failed to adjust brightness: ${t.message}", t)
        }
    }

    private fun parseDirection(raw: String?, fallback: ScrollDirection): ScrollDirection {
        return when (raw?.uppercase()) {
            "UP" -> ScrollDirection.UP
            "DOWN" -> ScrollDirection.DOWN
            "LEFT" -> ScrollDirection.LEFT
            "RIGHT" -> ScrollDirection.RIGHT
            else -> fallback
        }
    }
}
