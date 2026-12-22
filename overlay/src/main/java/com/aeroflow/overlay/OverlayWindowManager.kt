package com.aeroflow.overlay

import android.animation.ValueAnimator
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
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import com.aeroflow.core.cursor.CursorImageStore
import com.aeroflow.core.model.AirMouseState
import com.aeroflow.core.model.CursorConfig
import com.aeroflow.core.model.DiagnosticMetrics
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.OverlayConfig
import com.aeroflow.core.ports.OverlayControllerPort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Manages AeroFlow's `TYPE_APPLICATION_OVERLAY` windows:
 * 1. **Air Mouse Cursor Overlay**: non-touchable, smooth accelerated cursor with pinch pulse feedback.
 * 2. **Floating Control Panel Overlay**: draggable bubble ↔ compact Liquid Glass pill with magnetic snap-to-edge & auto-dim.
 * 3. **Floating Live Mini-Monitor Overlay**: draggable, resizable 3-snap-size shared camera preview container with privacy dot, magnetic snap-to-edge & auto-dim.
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

    private val _isFloatingMonitorShowing = MutableStateFlow(false)
    val isFloatingMonitorShowing: StateFlow<Boolean> = _isFloatingMonitorShowing.asStateFlow()

    private val _cursorNormalized = MutableStateFlow(0.5f to 0.5f)
    val cursorNormalized: StateFlow<Pair<Float, Float>> = _cursorNormalized.asStateFlow()

    val airMouseController = AirMouseController()
    val hapticFeedbackHelper = HapticFeedbackHelper(context)

    private var currentConfig: OverlayConfig = OverlayConfig()
    private var cursorConfig: CursorConfig = CursorConfig()
    private var accentColor: Int = Color.parseColor("#38BDF8")
    private var autoHideTimeoutMs: Long = DEFAULT_AUTO_HIDE_TIMEOUT_MS
    private var idleDimTimeoutMs: Long = DEFAULT_IDLE_DIM_TIMEOUT_MS

    private var cursorView: AirMouseCursorView? = null
    private var cursorParams: WindowManager.LayoutParams? = null
    private var cursorAnimator: ValueAnimator? = null
    private var shownX: Float? = null
    private var shownY: Float? = null
    private var activityX = 0f
    private var activityY = 0f
    private var customImageLoadedFor: Long? = null

    private var panelView: FloatingControlPanelView? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private var monitorView: FloatingMonitorView? = null
    private var monitorParams: WindowManager.LayoutParams? = null
    private var monitorOpacity: Float = 0.92f
    private var monitorSizeIndex: Int = 1
    private var pendingMonitorPreview: View? = null
    private var monitorCallbacks: FloatingMonitorView.MonitorCallbacks = object : FloatingMonitorView.MonitorCallbacks {
        override fun onExpandFullscreen() {}
        override fun onClose() { hideFloatingMonitor() }
    }

    private var lastIsRunning: Boolean = true
    private var lastIsPaused: Boolean = false
    private var lastCameraActive: Boolean = false
    private var lastSmartScrollEnabled: Boolean = true
    private var lastAirMouseEnabled: Boolean = false
    private var lastTrackerShortCode: String = "H"

    private val autoHideRunnable = Runnable {
        panelView?.setExpanded(false)
        panelView?.setDimmed(true)
    }

    private val panelDimRunnable = Runnable {
        if (panelView?.isExpanded == false) {
            panelView?.setDimmed(true)
        }
    }

    private val monitorDimRunnable = Runnable {
        monitorView?.setDimmed(true)
    }

    private val cursorHideRunnable = Runnable {
        cursorView?.animate()?.alpha(0f)?.setDuration(220L)?.start()
    }

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun getCursorNormalizedPosition(): Pair<Float, Float> = _cursorNormalized.value

    fun getCursorScreenPosition(): Pair<Float, Float> {
        val (nx, ny) = _cursorNormalized.value
        val (w, h) = getScreenSizePx()
        return (nx * w) to (ny * h)
    }

    fun setCursorStyle(style: CursorStyle) {
        setCursorConfig(cursorConfig.copy(style = style))
    }

    /** Applies persisted pointer appearance and motion settings. */
    fun setCursorConfig(config: CursorConfig) {
        val updated = config.sanitized()
        val changed = updated != cursorConfig
        cursorConfig = updated
        airMouseController.updateConfig(updated.toAirMouseConfig())
        if (!changed) return
        runOnMain {
            applyCursorAppearance()
            refreshCursorWindow()
            wakeCursor()
        }
    }

    fun setAccentColor(color: Int) {
        accentColor = color
        runOnMain {
            cursorView?.accentColor = resolveCursorColor()
            panelView?.updateStyle(currentConfig.opacity, config.bubbleSizeDpOrDefault(), color)
        }
    }

    private val config: OverlayConfig get() = currentConfig
    private fun OverlayConfig.bubbleSizeDpOrDefault(): Float = bubbleSizeDp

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

    fun updateTrackerModeShortCode(shortCode: String) {
        val clean = shortCode.ifBlank { "H" }
        lastTrackerShortCode = clean
        AeroFlowTileBridge.updateState(
            running = lastIsRunning,
            paused = lastIsPaused,
            modeLabel = clean
        )
        runOnMain {
            panelView?.updateTrackerShortCode(clean)
            monitorView?.setModeShortCode(clean)
        }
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
        AeroFlowTileBridge.updateState(running, paused, lastTrackerShortCode)
        runOnMain {
            panelView?.updateServiceState(
                running = running,
                paused = paused,
                cameraActive = cameraActive,
                smartScrollEnabled = smartScrollEnabled,
                airMouseEnabled = airMouseEnabled
            )
            monitorView?.setCameraActive(cameraActive && running && !paused)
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
        runOnMain {
            val view = cursorView ?: return@runOnMain
            view.visibility = if (currentConfig.showCursor) View.VISIBLE else View.GONE
            if (currentConfig.showCursor) moveCursorTo(move.screenX, move.screenY)
        }
        return move.normalizedX to move.normalizedY
    }

    // -------------------------------------------------------------------------
    // Floating Live Mini-Monitor API
    // -------------------------------------------------------------------------

    fun setFloatingMonitorCallbacks(
        onExpandFullscreen: () -> Unit,
        onClose: () -> Unit = { hideFloatingMonitor() },
        onSizeChanged: (Int) -> Unit = {}
    ) {
        monitorCallbacks = object : FloatingMonitorView.MonitorCallbacks {
            override fun onExpandFullscreen() = onExpandFullscreen()
            override fun onClose() {
                hideFloatingMonitor()
                onClose()
            }
            override fun onSizeChanged(sizeIndex: Int) {
                monitorSizeIndex = sizeIndex
                onSizeChanged(sizeIndex)
            }
        }
    }

    fun showFloatingMonitor(opacity: Float = monitorOpacity, sizeIndex: Int = monitorSizeIndex) {
        monitorOpacity = opacity.coerceIn(0.30f, 1.0f)
        monitorSizeIndex = sizeIndex.coerceIn(0, 2)
        if (!canDrawOverlays() || windowManager == null) return
        runOnMain {
            ensureMonitorAttached()
            monitorView?.setMonitorOpacity(monitorOpacity)
            monitorView?.setMonitorSize(monitorSizeIndex)
            monitorView?.setCameraActive(lastCameraActive && lastIsRunning && !lastIsPaused)
            monitorView?.setModeShortCode(lastTrackerShortCode)
            pendingMonitorPreview?.let {
                monitorView?.attachPreviewView(it)
                pendingMonitorPreview = null
            }
            _isFloatingMonitorShowing.value = monitorView != null
            scheduleMonitorDim()
        }
    }

    fun hideFloatingMonitor() {
        runOnMain {
            mainHandler.removeCallbacks(monitorDimRunnable)
            safeRemoveView(monitorView)
            monitorView = null
            monitorParams = null
            _isFloatingMonitorShowing.value = false
        }
    }

    fun setFloatingMonitorOpacity(opacity: Float) {
        monitorOpacity = opacity.coerceIn(0.30f, 1.0f)
        runOnMain {
            monitorView?.setMonitorOpacity(monitorOpacity)
            scheduleMonitorDim()
        }
    }

    fun setFloatingMonitorSize(sizeIndex: Int) {
        monitorSizeIndex = sizeIndex.coerceIn(0, 2)
        runOnMain {
            monitorView?.setMonitorSize(monitorSizeIndex)
            scheduleMonitorDim()
        }
    }

    fun getFloatingMonitorSurfaceContainer(): ViewGroup? = monitorView?.previewContainer

    fun attachFloatingMonitorPreview(previewView: View) {
        runOnMain {
            val view = monitorView
            if (view != null) {
                view.attachPreviewView(previewView)
            } else {
                pendingMonitorPreview = previewView
            }
        }
    }

    // -------------------------------------------------------------------------
    // OverlayControllerPort
    // -------------------------------------------------------------------------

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
            schedulePanelDim()
        }
    }

    override fun hide() {
        runOnMain {
            mainHandler.removeCallbacks(autoHideRunnable)
            mainHandler.removeCallbacks(panelDimRunnable)
            mainHandler.removeCallbacks(monitorDimRunnable)
            mainHandler.removeCallbacks(cursorHideRunnable)
            cursorAnimator?.cancel()
            cursorAnimator = null
            shownX = null
            shownY = null
            customImageLoadedFor = null
            safeRemoveView(cursorView)
            safeRemoveView(panelView)
            safeRemoveView(monitorView)
            cursorView = null
            cursorParams = null
            panelView = null
            panelParams = null
            monitorView = null
            monitorParams = null
            _isShowing.value = false
            _isFloatingMonitorShowing.value = false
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
                if (state.isPinching) wakeCursor()
                moveCursorTo(screenX, screenY)
            }
        }
    }

    override fun updateHandSkeleton(frames: List<HandFrame>) {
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
                monitorView?.setCameraActive(hasHand && lastIsRunning && !lastIsPaused)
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
        val shortCode = metrics.activeTrackingMode.shortCode
        if (shortCode != lastTrackerShortCode) {
            lastTrackerShortCode = shortCode
        }
        runOnMain {
            panelView?.updateActiveProfile(metrics.activeProfileName)
            panelView?.updateTrackerShortCode(shortCode)
            monitorView?.setModeShortCode(shortCode)
            if (currentConfig.showGestureLabel && metrics.lastGesture.isNotBlank()) {
                panelView?.updateGestureLabel(metrics.lastGesture, metrics.lastGestureConfidence)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Window attachment helpers
    // -------------------------------------------------------------------------

    private fun applyConfigInternal(config: OverlayConfig) {
        cursorView?.visibility = if (config.showCursor && lastAirMouseEnabled) View.VISIBLE else View.GONE
        if (cursorView?.cursorSizeDp != config.cursorSizeDp) {
            applyCursorAppearance()
            refreshCursorWindow()
            wakeCursor()
        }
        panelView?.updateStyle(config.opacity, config.bubbleSizeDp, accentColor)
        panelView?.updateTrackerShortCode(lastTrackerShortCode)
        panelView?.updateServiceState(
            running = lastIsRunning,
            paused = lastIsPaused,
            cameraActive = lastCameraActive,
            smartScrollEnabled = lastSmartScrollEnabled,
            airMouseEnabled = lastAirMouseEnabled
        )
    }

    private fun resolveCursorColor(): Int = cursorConfig.colorArgb?.toInt() ?: accentColor

    private fun applyCursorAppearance() {
        val view = cursorView ?: return
        view.cursorStyle = cursorConfig.style
        view.cursorSizeDp = currentConfig.cursorSizeDp
        view.accentColor = resolveCursorColor()
        view.cursorOpacity = cursorConfig.opacity
        view.glowEnabled = cursorConfig.glowEnabled
        view.clickAnimationEnabled = cursorConfig.clickAnimationEnabled
        view.trailEnabled = cursorConfig.trailEnabled
        if (customImageLoadedFor != cursorConfig.customImageRevision) {
            view.customBitmap = CursorImageStore.load(context)
            customImageLoadedFor = cursorConfig.customImageRevision
        }
    }

    /** Shows the pointer again and restarts the idle auto-hide countdown. */
    private fun wakeCursor() {
        val view = cursorView ?: return
        mainHandler.removeCallbacks(cursorHideRunnable)
        view.animate().cancel()
        view.alpha = view.cursorOpacity
        if (cursorConfig.autoHideMs > 0L) {
            mainHandler.postDelayed(cursorHideRunnable, cursorConfig.autoHideMs)
        }
    }

    /** Glides to the new position so ~15-30 FPS tracking still looks continuous. */
    private fun moveCursorTo(x: Float, y: Float) {
        if (hypot(x - activityX, y - activityY) > ACTIVITY_THRESHOLD_PX) {
            activityX = x
            activityY = y
            wakeCursor()
        }
        val fromX = shownX
        val fromY = shownY
        cursorAnimator?.cancel()
        if (fromX == null || fromY == null) {
            placeCursor(x, y)
            return
        }
        if (fromX == x && fromY == y) return
        cursorAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = GLIDE_MS
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                placeCursor(fromX + (x - fromX) * t, fromY + (y - fromY) * t)
            }
            start()
        }
    }

    private fun placeCursor(x: Float, y: Float) {
        val view = cursorView ?: return
        val params = cursorParams ?: return
        shownX = x
        shownY = y
        if (cursorConfig.trailEnabled) {
            view.setAnchor(x, y)
        } else {
            params.x = (x - params.width / 2f).toInt()
            params.y = (y - params.height / 2f).toInt()
            view.setAnchor(null, null)
            safeUpdateLayout(view, params)
        }
    }

    /** Full-screen window while the trail is on, otherwise a small one that follows the pointer. */
    private fun sizeCursorWindow(view: AirMouseCursorView, params: WindowManager.LayoutParams) {
        val (w, h) = getScreenSizePx()
        if (cursorConfig.trailEnabled) {
            params.width = w
            params.height = h
            params.x = 0
            params.y = 0
        } else {
            val extent = view.windowExtentPx()
            params.width = extent
            params.height = extent
            params.x = ((shownX ?: (w * 0.5f)) - extent / 2f).toInt()
            params.y = ((shownY ?: (h * 0.5f)) - extent / 2f).toInt()
        }
    }

    private fun refreshCursorWindow() {
        val view = cursorView ?: return
        val params = cursorParams ?: return
        sizeCursorWindow(view, params)
        safeUpdateLayout(view, params)
        val (w, h) = getScreenSizePx()
        placeCursor(shownX ?: (w * 0.5f), shownY ?: (h * 0.5f))
    }

    private fun ensureCursorAttached() {
        if (cursorView != null || windowManager == null) return
        val view = AirMouseCursorView(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Window coordinates must equal screen coordinates, or clicks land off the tip.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
            // Android 12+ blocks touches that pass through overlays more opaque than 0.8.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alpha = MAX_PASS_THROUGH_ALPHA
            }
        }

        cursorView = view
        cursorParams = params
        customImageLoadedFor = null
        applyCursorAppearance()
        view.visibility = if (currentConfig.showCursor && lastAirMouseEnabled) View.VISIBLE else View.GONE
        sizeCursorWindow(view, params)

        try {
            windowManager.addView(view, params)
        } catch (_: Throwable) {
            cursorView = null
            cursorParams = null
            return
        }
        val (w, h) = getScreenSizePx()
        placeCursor(w * 0.5f, h * 0.5f)
        wakeCursor()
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

            override fun onCycleTrackingMode() {
                scheduleAutoHideIfExpanded()
                panelCallbacks.onCycleTrackingMode()
            }

            override fun onRecenterNeutralPose() {
                scheduleAutoHideIfExpanded()
                panelCallbacks.onRecenterNeutralPose()
            }

            override fun onOpenLiveMonitor() {
                panelView?.setExpanded(false)
                panelCallbacks.onOpenLiveMonitor()
            }

            override fun onExpandedChanged(expanded: Boolean) {
                if (expanded) {
                    scheduleAutoHideIfExpanded()
                } else {
                    mainHandler.removeCallbacks(autoHideRunnable)
                    schedulePanelDim()
                }
                panelCallbacks.onExpandedChanged(expanded)
            }
        }

        val view = FloatingControlPanelView(context, wrappedCallbacks).apply {
            updateStyle(currentConfig.opacity, currentConfig.bubbleSizeDp, accentColor)
            updateTrackerShortCode(lastTrackerShortCode)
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
            x = EDGE_MARGIN_PX
            y = 260
        }

        attachDraggableEdgeSnapListener(
            view = view,
            params = params,
            onInteractionStart = {
                view.setDimmed(false)
                mainHandler.removeCallbacks(panelDimRunnable)
            },
            onTap = { view.toggleExpanded() },
            onDragFinished = {
                schedulePanelDim()
                if (view.isExpanded) scheduleAutoHideIfExpanded()
            }
        )

        try {
            windowManager.addView(view, params)
            panelView = view
            panelParams = params
        } catch (_: Throwable) {
            panelView = null
            panelParams = null
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureMonitorAttached() {
        if (monitorView != null || windowManager == null) return

        val view = FloatingMonitorView(context, monitorCallbacks).apply {
            setMonitorOpacity(monitorOpacity)
            setMonitorSize(monitorSizeIndex)
            setCameraActive(lastCameraActive && lastIsRunning && !lastIsPaused)
            setModeShortCode(lastTrackerShortCode)
        }

        val (screenW, _) = getScreenSizePx()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenW - 420).coerceAtLeast(EDGE_MARGIN_PX)
            y = 220
        }

        attachDraggableEdgeSnapListener(
            view = view,
            params = params,
            onInteractionStart = {
                view.setDimmed(false)
                mainHandler.removeCallbacks(monitorDimRunnable)
            },
            onTap = { scheduleMonitorDim() },
            onDragFinished = { scheduleMonitorDim() }
        )

        try {
            windowManager.addView(view, params)
            monitorView = view
            monitorParams = params
        } catch (_: Throwable) {
            monitorView = null
            monitorParams = null
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDraggableEdgeSnapListener(
        view: View,
        params: WindowManager.LayoutParams,
        onInteractionStart: () -> Unit,
        onTap: () -> Unit,
        onDragFinished: () -> Unit
    ) {
        var downRawX = 0f
        var downRawY = 0f
        var startParamX = 0
        var startParamY = 0
        var dragged = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    onInteractionStart()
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
                        onTap()
                    } else {
                        snapHorizontallyToNearestEdge(view, params)
                        onDragFinished()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun snapHorizontallyToNearestEdge(view: View, params: WindowManager.LayoutParams) {
        val (screenW, _) = getScreenSizePx()
        val viewW = view.width.coerceAtLeast(1)
        val centerX = params.x + viewW / 2
        val targetX = if (centerX < screenW / 2) {
            EDGE_MARGIN_PX
        } else {
            (screenW - viewW - EDGE_MARGIN_PX).coerceAtLeast(EDGE_MARGIN_PX)
        }
        if (targetX == params.x) return

        ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                safeUpdateLayout(view, params)
            }
            start()
        }
    }

    private fun scheduleAutoHideIfExpanded() {
        mainHandler.removeCallbacks(autoHideRunnable)
        panelView?.setDimmed(false)
        if (autoHideTimeoutMs > 0L && panelView?.isExpanded == true) {
            mainHandler.postDelayed(autoHideRunnable, autoHideTimeoutMs)
        }
    }

    private fun schedulePanelDim() {
        mainHandler.removeCallbacks(panelDimRunnable)
        if (idleDimTimeoutMs > 0L && panelView?.isExpanded == false) {
            mainHandler.postDelayed(panelDimRunnable, idleDimTimeoutMs)
        }
    }

    private fun scheduleMonitorDim() {
        mainHandler.removeCallbacks(monitorDimRunnable)
        if (idleDimTimeoutMs > 0L && monitorView != null) {
            mainHandler.postDelayed(monitorDimRunnable, idleDimTimeoutMs)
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
        const val DEFAULT_IDLE_DIM_TIMEOUT_MS = 4500L
        private const val EDGE_MARGIN_PX = 20
        private const val GLIDE_MS = 60L
        private const val ACTIVITY_THRESHOLD_PX = 3f
        private const val MAX_PASS_THROUGH_ALPHA = 0.8f
    }
}
