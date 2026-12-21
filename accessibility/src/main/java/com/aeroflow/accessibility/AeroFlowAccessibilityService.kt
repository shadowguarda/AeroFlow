package com.aeroflow.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.aeroflow.core.util.AeroResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * AeroFlow AccessibilityService responsible for:
 * - Event-driven foreground app package detection via TYPE_WINDOW_STATE_CHANGED (no polling).
 * - Dispatching touch gestures (tap, double tap, long press, swipe, scroll, drag, hold/release).
 * - Executing global navigation actions (Back, Home, Recents, Notifications, Quick Settings, Screenshot).
 */
class AeroFlowAccessibilityService : AccessibilityService() {

    private var activeStroke: GestureDescription.StrokeDescription? = null
    private var lastStrokeX: Float = 0f
    private var lastStrokeY: Float = 0f

    override fun onServiceConnected() {
        super.onServiceConnected()
        ServiceBridge.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank()) {
                ServiceBridge.updateForegroundPackage(pkg)
            }
        }
    }

    override fun onInterrupt() {
        activeStroke = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        activeStroke = null
        ServiceBridge.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        activeStroke = null
        ServiceBridge.detach(this)
        super.onDestroy()
    }

    // -------------------------------------------------------------------------
    // Screen geometry
    // -------------------------------------------------------------------------

    fun getScreenSizePx(): Pair<Int, Int> {
        val wm = getSystemService(WINDOW_SERVICE) as? WindowManager
            ?: return 1080 to 2400

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().coerceAtLeast(1) to bounds.height().coerceAtLeast(1)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels.coerceAtLeast(1) to metrics.heightPixels.coerceAtLeast(1)
        }
    }

    fun normalizedToPx(xNormalized: Float, yNormalized: Float): Pair<Float, Float> {
        val (w, h) = getScreenSizePx()
        val x = (xNormalized.coerceIn(0f, 1f) * w).coerceIn(1f, (w - 1).coerceAtLeast(1).toFloat())
        val y = (yNormalized.coerceIn(0f, 1f) * h).coerceIn(1f, (h - 1).coerceAtLeast(1).toFloat())
        return x to y
    }

    // -------------------------------------------------------------------------
    // Global Navigation Actions
    // -------------------------------------------------------------------------

    fun performBack(): AeroResult<Unit> = executeGlobalAction(GLOBAL_ACTION_BACK, "Back")

    fun performHome(): AeroResult<Unit> = executeGlobalAction(GLOBAL_ACTION_HOME, "Home")

    fun performRecents(): AeroResult<Unit> = executeGlobalAction(GLOBAL_ACTION_RECENTS, "Recents")

    fun performNotifications(): AeroResult<Unit> =
        executeGlobalAction(GLOBAL_ACTION_NOTIFICATIONS, "Notifications")

    fun performQuickSettings(): AeroResult<Unit> =
        executeGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS, "Quick Settings")

    fun performScreenshot(): AeroResult<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return AeroResult.Error("Screenshot requires Android 9 (API 28) or higher.")
        }
        return executeGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT, "Screenshot")
    }

    private fun executeGlobalAction(action: Int, label: String): AeroResult<Unit> {
        return try {
            val ok = performGlobalAction(action)
            if (ok) {
                AeroResult.Success(Unit)
            } else {
                AeroResult.Error("Failed to perform global action: $label")
            }
        } catch (t: Throwable) {
            AeroResult.Error("Error performing global action $label: ${t.message}", t)
        }
    }

    // -------------------------------------------------------------------------
    // Gesture Dispatch Helpers
    // -------------------------------------------------------------------------

    suspend fun performTap(
        xPx: Float,
        yPx: Float,
        durationMs: Long = 50L
    ): AeroResult<Unit> {
        val path = Path().apply { moveTo(xPx, yPx) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(20L, 300L))
        return dispatchSingleStroke(stroke, "Tap")
    }

    suspend fun performDoubleTap(
        xPx: Float,
        yPx: Float,
        tapDurationMs: Long = 45L,
        intervalMs: Long = 90L
    ): AeroResult<Unit> {
        val first = performTap(xPx, yPx, tapDurationMs)
        if (first.isError) return first
        delay(intervalMs.coerceIn(50L, 250L))
        return performTap(xPx, yPx, tapDurationMs)
    }

    suspend fun performLongPress(
        xPx: Float,
        yPx: Float,
        durationMs: Long = 600L
    ): AeroResult<Unit> {
        val path = Path().apply { moveTo(xPx, yPx) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(350L, 2500L))
        return dispatchSingleStroke(stroke, "Long press")
    }

    suspend fun performSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 220L
    ): AeroResult<Unit> {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(50L, 2000L))
        return dispatchSingleStroke(stroke, "Swipe")
    }

    suspend fun performScroll(
        direction: ScrollDirection,
        distanceFraction: Float = 0.52f,
        durationMs: Long = 260L
    ): AeroResult<Unit> {
        val (w, h) = getScreenSizePx()
        val frac = distanceFraction.coerceIn(0.10f, 0.85f)
        val cx = w * 0.5f
        val cy = h * 0.5f

        val (startX, startY, endX, endY) = when (direction) {
            // Scroll down means drag content upward (finger moves from bottom toward top).
            ScrollDirection.DOWN -> Quad(cx, cy + h * frac * 0.5f, cx, cy - h * frac * 0.5f)
            ScrollDirection.UP -> Quad(cx, cy - h * frac * 0.5f, cx, cy + h * frac * 0.5f)
            ScrollDirection.RIGHT -> Quad(cx + w * frac * 0.5f, cy, cx - w * frac * 0.5f, cy)
            ScrollDirection.LEFT -> Quad(cx - w * frac * 0.5f, cy, cx + w * frac * 0.5f, cy)
        }

        return performSwipe(
            startX = startX.coerceIn(1f, (w - 1).toFloat()),
            startY = startY.coerceIn(1f, (h - 1).toFloat()),
            endX = endX.coerceIn(1f, (w - 1).toFloat()),
            endY = endY.coerceIn(1f, (h - 1).toFloat()),
            durationMs = durationMs
        )
    }

    suspend fun performSmoothScroll(
        direction: ScrollDirection,
        distanceFraction: Float = 0.30f,
        durationMs: Long = 380L
    ): AeroResult<Unit> = performScroll(direction, distanceFraction, durationMs)

    suspend fun performPageScroll(
        direction: ScrollDirection,
        distanceFraction: Float = 0.78f,
        durationMs: Long = 210L
    ): AeroResult<Unit> = performScroll(direction, distanceFraction, durationMs)

    suspend fun performReelsSwipe(
        next: Boolean,
        durationMs: Long = 175L
    ): AeroResult<Unit> {
        val (w, h) = getScreenSizePx()
        val x = w * 0.5f
        val startY = if (next) h * 0.78f else h * 0.24f
        val endY = if (next) h * 0.20f else h * 0.78f
        return performSwipe(x, startY, x, endY, durationMs)
    }

    suspend fun performDrag(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 350L
    ): AeroResult<Unit> = performSwipe(startX, startY, endX, endY, durationMs.coerceIn(120L, 3000L))

    /**
     * Begins a continuous held stroke at (xPx, yPx) using `willContinue = true`.
     */
    suspend fun startHold(
        xPx: Float,
        yPx: Float,
        initialDurationMs: Long = 50L
    ): AeroResult<Unit> {
        val path = Path().apply { moveTo(xPx, yPx) }
        val stroke = GestureDescription.StrokeDescription(
            path,
            0L,
            initialDurationMs.coerceIn(20L, 200L),
            true
        )
        val result = dispatchSingleStroke(stroke, "Hold start")
        if (result.isSuccess) {
            activeStroke = stroke
            lastStrokeX = xPx
            lastStrokeY = yPx
        }
        return result
    }

    /**
     * Continues an active held stroke toward (toX, toY).
     */
    suspend fun continueDrag(
        toX: Float,
        toY: Float,
        durationMs: Long = 60L
    ): AeroResult<Unit> {
        val previous = activeStroke ?: return startHold(toX, toY, durationMs)
        val path = Path().apply {
            moveTo(lastStrokeX, lastStrokeY)
            lineTo(toX, toY)
        }
        val nextStroke = previous.continueStroke(path, 0L, durationMs.coerceIn(20L, 300L), true)
        val result = dispatchSingleStroke(nextStroke, "Drag move")
        if (result.isSuccess) {
            activeStroke = nextStroke
            lastStrokeX = toX
            lastStrokeY = toY
        }
        return result
    }

    /**
     * Releases any active held stroke at (xPx, yPx).
     */
    suspend fun releaseHold(
        xPx: Float = lastStrokeX,
        yPx: Float = lastStrokeY,
        durationMs: Long = 40L
    ): AeroResult<Unit> {
        val previous = activeStroke ?: return AeroResult.Success(Unit)
        val path = Path().apply {
            moveTo(lastStrokeX, lastStrokeY)
            lineTo(xPx, yPx)
        }
        val endStroke = previous.continueStroke(path, 0L, durationMs.coerceIn(20L, 200L), false)
        activeStroke = null
        return dispatchSingleStroke(endStroke, "Release hold")
    }

    private suspend fun dispatchSingleStroke(
        stroke: GestureDescription.StrokeDescription,
        label: String
    ): AeroResult<Unit> = suspendCancellableCoroutine { continuation ->
        try {
            val gesture = GestureDescription.Builder()
                .addStroke(stroke)
                .build()

            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) {
                            continuation.resume(AeroResult.Success(Unit))
                        }
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) {
                            continuation.resume(AeroResult.Error("$label gesture was cancelled."))
                        }
                    }
                },
                null
            )

            if (!dispatched && continuation.isActive) {
                continuation.resume(AeroResult.Error("System rejected $label gesture dispatch."))
            }
        } catch (t: Throwable) {
            if (continuation.isActive) {
                continuation.resume(AeroResult.Error("Error dispatching $label: ${t.message}", t))
            }
        }
    }

    private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)

    companion object {
        val isConnected: StateFlow<Boolean>
            get() = ServiceBridge.isConnected

        val foregroundPackage: StateFlow<String?>
            get() = ServiceBridge.foregroundPackage

        fun getInstance(): AeroFlowAccessibilityService? = ServiceBridge.getService()
    }
}
