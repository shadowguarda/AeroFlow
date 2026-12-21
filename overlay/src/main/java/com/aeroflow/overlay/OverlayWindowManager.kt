package com.aeroflow.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.aeroflow.core.model.AirMouseState
import com.aeroflow.core.model.DiagnosticMetrics
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.OverlayConfig
import com.aeroflow.core.ports.OverlayControllerPort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Manages AeroFlow's `TYPE_APPLICATION_OVERLAY` windows:
 * 1. **Air Mouse Cursor Overlay**: non-touchable, smooth accelerated cursor with pinch pulse feedback.
 * 2. **Floating Control Panel Overlay**: draggable bubble ↔ compact glass-style control panel.
 *
 * Safely guards all `WindowManager` operations with [Settings.canDrawOverlays] and main-thread dispatch.
 */
class OverlayWindowManager(
    private val context: Context,
    private val panelCallbacks: FloatingControlPanelView.PanelCallbacks = object : FloatingControlPanelView.PanelCallbacks {
        override fun onToggleStartStop() {}
        override fun onTogglePauseResume() {}
        override fun onToggleSmartScroll() {}
        override fun onToggleAirMouse() {}
        override fun onOpenQuickSettings() {}
    }
) : OverlayControllerPort {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private val _isShowing = MutableStateFlow(false)
    override val isShowing: StateFlow<Boolean> = _isShowing.asStateFlow()

    private val _cursorNormalized = MutableStateFlow(0.5f to 0.5f)
    val cursorNormalized: StateFlow<Pair<Float, Float>> = _cursorNormalized.asStateFlow()

    val airMouseController = AirMouseController()
    val hapticFeedbackHelper = HapticFeedbackHelper(context)

    private var currentConfig: OverlayConfig = OverlayConfig()
    private var cursorStyle: CursorStyle = CursorStyle.NEON
    private var accentColor: Int = Color.parseColor("#38BDF8")
    private var autoHideTimeoutMs: Long = DEFAULT_AUTO_HIDE_TIMEOUT_MS

    private var cursorView: AirMouseCursorView? = null
    private var cursorParams: WindowManager.LayoutParams? = null

    private var panelView: FloatingControlPanelView? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private var lastIsRunning: Boolean = true
    private var lastIsPaused: Boolean = false
    private var lastCameraActive: Boolean = false
    private var lastSmartScrollEnabled: Boolean = true
    private var lastAirMouseEnabled: Boolean = false

    private val autoHideRunnable = Runnable {
        panelView?.setExpanded(false)
    }

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun getCursorNormalizedPosition(): Pair<Float, Float> = _cursorNormalized.value

    fun getCursorScreenPosition(): Pair<Float, Float> {
        val (nx, ny) = _cursorNormalized.value
        val (w, h) = getScreenSizePx()
        return (nx * w) to (ny * h)
    }

    fun setCursorStyle(style: CursorStyle) {
        cursorStyle = style
        runOnMain { cursorView?.cursorStyle = style }
    }

    fun setAccentColor(color: Int) {
        accentColor = color
        runOnMain {
            cursorView?.accentColor = color
            panelView?.updateStyle(currentConfig.opacity, currentConfig.bubbleSizeDp, color)
        }
    }

    fun setAutoHideTimeoutMs(timeoutMs: Long) {
        autoHideTimeoutMs = timeoutMs.coerceAtLeast(0L)
        scheduleAutoHideIfExpanded()
    }

    fun setAirMouseConfig(config: AirMouseConfig) {
        airMouseController.updateConfig(config)
    }

    fun setHapticsEnabled(enabled: Boolean) {
        hapticFeedbackHelper.setEnabled(enabled)
    }

    fun updateServiceState(
        running: Boolean,
        paused: Boolean,
        cameraActive: Boolean,
        smartScrollEnabled: Boolean,
        airMouseEnabled: Boolean
    ) {
        lastIsRunning = running
        lastIsPaused = paused
        lastCameraActive = cameraActive
        lastSmartScrollEnabled = smartScrollEnabled
        lastAirMouseEnabled = airMouseEnabled
        runOnMain {
            panelView?.updateServiceState(
                running = running,
                paused = paused,
                cameraActive = cameraActive,
                smartScrollEnabled = smartScrollEnabled,
                airMouseEnabled = airMouseEnabled
            )
            cursorView?.visibility = if (currentConfig.showCursor && airMouseEnabled) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }
    }

    fun moveCursorFromRawNormalized(rawX: Float, rawY: Float): Pair<Float, Float> {
        val (w, h) = getScreenSizePx()
        airMouseController.updateScreenSize(w, h)
        val move = airMouseController.processNormalizedInput(rawX, rawY)
        _cursorNormalized.value = move.normalizedX to move.normalizedY
        positionCursorOnMain(move.screenX, move.screenY, show = currentConfig.showCursor)
        return move.normalizedX to move.normalizedY
    }

    override fun show(config: OverlayConfig) {
        currentConfig = config
        if (!config.enabled || !canDrawOverlays() || windowManager == null) {
            return
        }
        runOnMain {
            ensureCursorAttached()
            ensurePanelAttached()
            applyConfigInternal(config)
            _isShowing.value = (cursorView != null || panelView != null)
        }
    }

    override fun hide() {
        runOnMain {
            mainHandler.removeCallbacks(autoHideRunnable)
            safeRemoveView(cursorView)
            safeRemoveView(panelView)
            cursorView = null
            cursorParams = null
            panelView = null
            panelParams = null
            _isShowing.value = false
        }
    }

    override fun updateConfig(config: OverlayConfig) {
        currentConfig = config
        if (!config.enabled) {
            hide()
            return
        }
        if (!_isShowing.value) {
            show(config)
            return
        }
        runOnMain { applyConfigInternal(config) }
    }

    override fun updateCursor(state: AirMouseState) {
        val (w, h) = getScreenSizePx()
        airMouseController.updateScreenSize(w, h)
        val nx = state.cursorX.coerceIn(0f, 1f)
        val ny = state.cursorY.coerceIn(0f, 1f)
        _cursorNormalized.value = nx to ny
        val screenX = nx * w
        val screenY = ny * h

        runOnMain {
            val view = cursorView ?: return@runOnMain
            view.visibility = if (currentConfig.showCursor && state.active) View.VISIBLE else View.GONE
            view.setPinchActive(state.isPinching, state.isDragging)
            view.setDwellProgress(state.dwellProgress)
            if (state.active) {
                updateCursorLayoutPosition(screenX, screenY)
            }
        }
    }

    override fun updateHandSkeleton(frames: List<HandFrame>) {
        // Lightweight overlay mode keeps GPU usage minimal on budget devices.
        // Hand count updates camera status indicator implicitly when frames are non-empty.
        val hasHand = frames.isNotEmpty()
        if (hasHand != lastCameraActive) {
            lastCameraActive = hasHand
            runOnMain {
                panelView?.updateServiceState(
                    running = lastIsRunning,
                    paused = lastIsPaused,
                    cameraActive = hasHand,
                    smartScrollEnabled = lastSmartScrollEnabled,
                    airMouseEnabled = lastAirMouseEnabled
                )
            }
        }
    }

    override fun showGestureFeedback(label: String, confidence: Float) {
        if (!currentConfig.showGestureLabel) return
        runOnMain {
            panelView?.updateGestureLabel(label, confidence)
        }
    }

    override fun updateMetrics(metrics: DiagnosticMetrics) {
        runOnMain {
            panelView?.updateActiveProfile(metrics.activeProfileName)
            if (currentConfig.showGestureLabel && metrics.lastGesture.isNotBlank()) {
                panelView?.updateGestureLabel(metrics.lastGesture, metrics.lastGestureConfidence)
            }
        }
    }

    private fun applyConfigInternal(config: OverlayConfig) {
        cursorView?.apply {
            cursorSizeDp = config.cursorSizeDp
            cursorOpacity = config.opacity
            cursorStyle = this@OverlayWindowManager.cursorStyle
            accentColor = this@OverlayWindowManager.accentColor
            visibility = if (config.showCursor && lastAirMouseEnabled) View.VISIBLE else View.GONE
        }
        panelView?.updateStyle(config.opacity, config.bubbleSizeDp, accentColor)
        panelView?.updateServiceState(
            running = lastIsRunning,
            paused = lastIsPaused,
            cameraActive = lastCameraActive,
            smartScrollEnabled = lastSmartScrollEnabled,
            airMouseEnabled = lastAirMouseEnabled
        )
    }

    private fun ensureCursorAttached() {
        if (cursorView != null || windowManager == null) return
        val view = AirMouseCursorView(context).apply {
            cursorStyle = this@OverlayWindowManager.cursorStyle
            cursorSizeDp = currentConfig.cursorSizeDp
            cursorOpacity = currentConfig.opacity
            accentColor = this@OverlayWindowManager.accentColor
            visibility = if (currentConfig.showCursor && lastAirMouseEnabled) View.VISIBLE else View.GONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val (w, h) = getScreenSizePx()
            x = (w * 0.5f).toInt()
            y = (h * 0.5f).toInt()
        }

        try {
            windowManager.addView(view, params)
            cursorView = view
            cursorParams = params
        } catch (_: Throwable) {
            cursorView = null
            cursorParams = null
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensurePanelAttached() {
        if (panelView != null || windowManager == null) return

        val wrappedCallbacks = object : FloatingControlPanelView.PanelCallbacks {
            override fun onToggleStartStop() {
                scheduleAutoHideIfExpanded()
                panelCallbacks.onToggleStartStop()
            }

            override fun onTogglePauseResume() {
                scheduleAutoHideIfExpanded()
                panelCallbacks.onTogglePauseResume()
            }

            override fun onToggleSmartScroll() {
                scheduleAutoHideIfExpanded()
                panelCallbacks.onToggleSmartScroll()
            }

            override fun onToggleAirMouse() {
                scheduleAutoHideIfExpanded()
                panelCallbacks.onToggleAirMouse()
            }

            override fun onOpenQuickSettings() {
                panelView?.setExpanded(false)
                panelCallbacks.onOpenQuickSettings()
            }

            override fun onExpandedChanged(expanded: Boolean) {
                if (expanded) {
                    scheduleAutoHideIfExpanded()
                } else {
                    mainHandler.removeCallbacks(autoHideRunnable)
                }
                panelCallbacks.onExpandedChanged(expanded)
            }
        }

        val view = FloatingControlPanelView(context, wrappedCallbacks).apply {
            updateStyle(currentConfig.opacity, currentConfig.bubbleSizeDp, accentColor)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 260
        }

        var downRawX = 0f
        var downRawY = 0f
        var startParamX = 0
        var startParamY = 0
        var dragged = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startParamX = params.x
                    startParamY = params.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragged && (abs(dx) > 10f || abs(dy) > 10f)) {
                        dragged = true
                    }
                    if (dragged) {
                        val (w, h) = getScreenSizePx()
                        params.x = (startParamX + dx.toInt()).coerceIn(0, (w - view.width).coerceAtLeast(0))
                        params.y = (startParamY + dy.toInt()).coerceIn(0, (h - view.height).coerceAtLeast(0))
                        safeUpdateLayout(view, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        view.toggleExpanded()
                    } else {
                        scheduleAutoHideIfExpanded()
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(view, params)
            panelView = view
            panelParams = params
        } catch (_: Throwable) {
            panelView = null
            panelParams = null
        }
    }

    private fun positionCursorOnMain(screenX: Float, screenY: Float, show: Boolean) {
        runOnMain {
            val view = cursorView ?: return@runOnMain
            view.visibility = if (show) View.VISIBLE else View.GONE
            if (show) {
                updateCursorLayoutPosition(screenX, screenY)
            }
        }
    }

    private fun updateCursorLayoutPosition(screenX: Float, screenY: Float) {
        val view = cursorView ?: return
        val params = cursorParams ?: return
        val halfW = (view.measuredWidth.takeIf { it > 0 } ?: 64) / 2
        val halfH = (view.measuredHeight.takeIf { it > 0 } ?: 64) / 2
        params.x = (screenX - halfW).toInt()
        params.y = (screenY - halfH).toInt()
        safeUpdateLayout(view, params)
    }

    private fun scheduleAutoHideIfExpanded() {
        mainHandler.removeCallbacks(autoHideRunnable)
        if (autoHideTimeoutMs > 0L && panelView?.isExpanded == true) {
            mainHandler.postDelayed(autoHideRunnable, autoHideTimeoutMs)
        }
    }

    private fun safeUpdateLayout(view: View, params: WindowManager.LayoutParams) {
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (_: Throwable) {
            // View may already be detached during rapid teardown.
        }
    }

    private fun safeRemoveView(view: View?) {
        if (view == null) return
        try {
            windowManager?.removeView(view)
        } catch (_: Throwable) {
            // Ignore if already removed.
        }
    }

    private fun getScreenSizePx(): Pair<Int, Int> {
        val wm = windowManager ?: return 1080 to 2400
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

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        const val DEFAULT_AUTO_HIDE_TIMEOUT_MS = 6000L
    }
}
