package com.aeroflow.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Sleek AMOLED Liquid Glass floating control panel (no expensive real-time blur).
 *
 * Palette:
 * - `#0B0B12` translucent glass fill
 * - Subtle top-edge luminous border (`#8B5CF6` → `#38BDF8` accent hairline)
 * - 8dp spacing rhythm & crisp typography
 * - Smooth spring-like scale/alpha transition between bubble and expanded control pill
 * - Subtle auto-dim when idle
 * - Multi-modal tracker badge (`H` / `Hd` / `F` / `P` / `H+Hd`), quick mode cycle,
 *   Recenter Neutral Pose, Open Live Monitor, Pause/Resume, and Air Mouse toggle
 */
class FloatingControlPanelView(
    context: Context,
    private val callbacks: PanelCallbacks
) : FrameLayout(context) {

    interface PanelCallbacks {
        fun onToggleStartStop()
        fun onTogglePauseResume()
        fun onToggleSmartScroll()
        fun onToggleAirMouse()
        fun onOpenQuickSettings()
        fun onCycleTrackingMode() {}
        fun onRecenterNeutralPose() {}
        fun onOpenLiveMonitor() {}
        fun onExpandedChanged(expanded: Boolean) {}
    }

    var isExpanded: Boolean = false
        private set

    private var accentColor: Int = ACCENT_BLUE
    private var panelOpacity: Float = 0.92f
    private var isDimmed: Boolean = false
    private var bubbleSizeDp: Float = 48f

    private var isRunning: Boolean = true
    private var isPaused: Boolean = false
    private var smartScrollEnabled: Boolean = true
    private var airMouseEnabled: Boolean = false
    private var cameraActive: Boolean = false
    private var trackerShortCode: String = "H"

    private val bubbleContainer: FrameLayout
    private val bubbleDot: View
    private val bubbleModeLabel: TextView
    private val panelContainer: LinearLayout

    private val cameraStatusDot: View
    private val trackerBadge: TextView
    private val gestureReadout: TextView
    private val profileChip: TextView
    private val startStopButton: TextView
    private val pauseResumeButton: TextView
    private val modeCycleChip: TextView
    private val recenterChip: TextView
    private val monitorChip: TextView
    private val smartScrollChip: TextView
    private val airMouseChip: TextView
    private val quickSettingsButton: TextView

    init {
        alpha = panelOpacity
        clipChildren = false
        clipToPadding = false

        // --- Compact Liquid Glass Bubble ---
        bubbleContainer = FrameLayout(context).apply {
            background = buildLiquidGlassDrawable(
                fillColor = GLASS_FILL_COLOR,
                cornerRadiusDp = 999f,
                topHairline = true
            )
            elevation = dpToPx(8f)
        }
        bubbleDot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
        }
        val dotSize = dpToPx(8f).toInt()
        bubbleContainer.addView(
            bubbleDot,
            LayoutParams(dotSize, dotSize, Gravity.TOP or Gravity.END).apply {
                topMargin = dpToPx(6f).toInt()
                marginEnd = dpToPx(6f).toInt()
            }
        )
        bubbleModeLabel = TextView(context).apply {
            text = trackerShortCode
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        bubbleContainer.addView(
            bubbleModeLabel,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
        addView(bubbleContainer, createBubbleLayoutParams())

        // --- Expanded AMOLED Liquid Glass Control Pill ---
        panelContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padH = dpToPx(12f).toInt()
            val padV = dpToPx(10f).toInt()
            setPadding(padH, padV, padH, padV)
            background = buildLiquidGlassDrawable(
                fillColor = GLASS_FILL_COLOR,
                cornerRadiusDp = 20f,
                topHairline = true
            )
            elevation = dpToPx(10f)
            visibility = View.GONE
            pivotX = 0f
            pivotY = 0f
        }

        // Header row: camera dot + tracker badge + title + active profile chip + collapse button
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        cameraStatusDot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#EF4444"))
            }
        }
        val camDotSize = dpToPx(8f).toInt()
        headerRow.addView(
            cameraStatusDot,
            LinearLayout.LayoutParams(camDotSize, camDotSize).apply {
                marginEnd = dpToPx(6f).toInt()
            }
        )

        trackerBadge = TextView(context).apply {
            text = trackerShortCode
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setTypeface(typeface, Typeface.BOLD)
            val px = dpToPx(6f).toInt()
            val py = dpToPx(1.5f).toInt()
            setPadding(px, py, px, py)
            background = buildPillDrawable(
                fillColor = Color.argb(120, 139, 92, 246),
                strokeColor = Color.argb(165, 56, 189, 248),
                cornerRadiusDp = 99f
            )
            setOnClickListener { callbacks.onCycleTrackingMode() }
        }
        headerRow.addView(
            trackerBadge,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpToPx(6f).toInt()
            }
        )

        val titleView = TextView(context).apply {
            text = "AeroFlow"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.02f
        }
        headerRow.addView(
            titleView,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        profileChip = TextView(context).apply {
            text = "Default"
            setTextColor(Color.parseColor("#E0F2FE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setTypeface(typeface, Typeface.BOLD)
            val px = dpToPx(7f).toInt()
            val py = dpToPx(2f).toInt()
            setPadding(px, py, px, py)
            background = buildPillDrawable(
                fillColor = Color.argb(52, 56, 189, 248),
                strokeColor = Color.argb(125, 56, 189, 248),
                cornerRadiusDp = 99f
            )
        }
        headerRow.addView(
            profileChip,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpToPx(4f).toInt()
            }
        )

        val collapseButton = TextView(context).apply {
            text = "×"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            val s = dpToPx(22f).toInt()
            layoutParams = LinearLayout.LayoutParams(s, s)
            setOnClickListener { setExpanded(false) }
        }
        headerRow.addView(collapseButton)
        panelContainer.addView(headerRow)

        // Live gesture readout
        gestureReadout = TextView(context).apply {
            text = "Gesture: Ready"
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dpToPx(7f).toInt(), 0, dpToPx(7f).toInt())
        }
        panelContainer.addView(gestureReadout)

        // Primary controls row: Start/Stop & Pause/Resume
        val primaryRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        startStopButton = createActionButton("Stop") {
            callbacks.onToggleStartStop()
        }
        pauseResumeButton = createActionButton("Pause") {
            callbacks.onTogglePauseResume()
        }
        primaryRow.addView(
            startStopButton,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpToPx(6f).toInt()
            }
        )
        primaryRow.addView(
            pauseResumeButton,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        panelContainer.addView(primaryRow)

        // Quick multi-modal row: Mode Cycle, Recenter Neutral Pose, Live Monitor
        val multiModalRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dpToPx(6f).toInt(), 0, 0)
        }
        modeCycleChip = createChipButton("Mode: H") {
            callbacks.onCycleTrackingMode()
        }
        recenterChip = createChipButton("Recenter") {
            callbacks.onRecenterNeutralPose()
        }
        monitorChip = createChipButton("Monitor") {
            callbacks.onOpenLiveMonitor()
        }
        multiModalRow.addView(
            modeCycleChip,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpToPx(5f).toInt()
            }
        )
        multiModalRow.addView(
            recenterChip,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpToPx(5f).toInt()
            }
        )
        multiModalRow.addView(
            monitorChip,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        panelContainer.addView(multiModalRow)

        // Secondary toggles row: Smart Scroll, Air Mouse, Prefs
        val togglesRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dpToPx(6f).toInt(), 0, 0)
        }
        smartScrollChip = createChipButton("Scroll") {
            callbacks.onToggleSmartScroll()
        }
        airMouseChip = createChipButton("Cursor") {
            callbacks.onToggleAirMouse()
        }
        quickSettingsButton = createChipButton("Prefs") {
            callbacks.onOpenQuickSettings()
        }
        togglesRow.addView(
            smartScrollChip,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpToPx(5f).toInt()
            }
        )
        togglesRow.addView(
            airMouseChip,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpToPx(5f).toInt()
            }
        )
        togglesRow.addView(
            quickSettingsButton,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        panelContainer.addView(togglesRow)

        val panelWidth = dpToPx(248f).toInt()
        addView(
            panelContainer,
            LayoutParams(panelWidth, LayoutParams.WRAP_CONTENT)
        )

        refreshVisualState()
    }

    fun setExpanded(expanded: Boolean) {
        if (isExpanded == expanded) return
        isExpanded = expanded
        if (expanded) setDimmed(false)
        animateTransition(expanded)
        callbacks.onExpandedChanged(expanded)
    }

    fun setDimmed(dimmed: Boolean) {
        if (isDimmed == dimmed) return
        isDimmed = dimmed
        val targetAlpha = if (dimmed) (panelOpacity * 0.50f).coerceAtLeast(0.28f) else panelOpacity
        animate().alpha(targetAlpha).setDuration(220L).start()
    }

    fun updateTrackerShortCode(shortCode: String) {
        val clean = shortCode.ifBlank { "H" }
        trackerShortCode = clean
        bubbleModeLabel.text = clean
        trackerBadge.text = clean
        modeCycleChip.text = "Mode: $clean"
    }

    private fun animateTransition(expanded: Boolean) {
        bubbleContainer.animate().cancel()
        panelContainer.animate().cancel()

        if (expanded) {
            bubbleContainer.animate()
                .alpha(0f)
                .scaleX(0.8f)
                .scaleY(0.8f)
                .setDuration(120L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { bubbleContainer.visibility = View.GONE }
                .start()

            panelContainer.visibility = View.VISIBLE
            panelContainer.alpha = 0f
            panelContainer.scaleX = 0.86f
            panelContainer.scaleY = 0.86f
            panelContainer.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220L)
                .setInterpolator(OvershootInterpolator(1.1f))
                .start()
        } else {
            panelContainer.animate()
                .alpha(0f)
                .scaleX(0.86f)
                .scaleY(0.86f)
                .setDuration(140L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { panelContainer.visibility = View.GONE }
                .start()

            bubbleContainer.visibility = View.VISIBLE
            bubbleContainer.alpha = 0f
            bubbleContainer.scaleX = 0.8f
            bubbleContainer.scaleY = 0.8f
            bubbleContainer.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(200L)
                .setInterpolator(OvershootInterpolator(1.2f))
                .start()
        }
    }

    fun toggleExpanded() {
        setExpanded(!isExpanded)
    }

    fun updateStyle(opacity: Float, bubbleSizeDp: Float, accentColor: Int = this.accentColor) {
        this.panelOpacity = opacity.coerceIn(0.35f, 1.0f)
        this.bubbleSizeDp = bubbleSizeDp.coerceIn(36f, 76f)
        this.accentColor = accentColor
        if (!isDimmed) {
            alpha = this.panelOpacity
        }
        bubbleContainer.layoutParams = createBubbleLayoutParams()
        refreshVisualState()
    }

    fun updateServiceState(
        running: Boolean,
        paused: Boolean,
        cameraActive: Boolean,
        smartScrollEnabled: Boolean,
        airMouseEnabled: Boolean
    ) {
        this.isRunning = running
        this.isPaused = paused
        this.cameraActive = cameraActive
        this.smartScrollEnabled = smartScrollEnabled
        this.airMouseEnabled = airMouseEnabled
        refreshVisualState()
    }

    fun updateGestureLabel(label: String, confidence: Float) {
        val pct = (confidence.coerceIn(0f, 1f) * 100f).toInt()
        gestureReadout.text = if (confidence > 0f) {
            "Gesture: $label ($pct%)"
        } else {
            "Gesture: $label"
        }
    }

    fun updateActiveProfile(profileName: String) {
        profileChip.text = profileName.ifBlank { "Default" }
    }

    private fun refreshVisualState() {
        val dotColor = when {
            !isRunning -> Color.parseColor("#EF4444")
            isPaused -> Color.parseColor("#F59E0B")
            cameraActive -> Color.parseColor("#10B981")
            else -> accentColor
        }
        (bubbleDot.background as? GradientDrawable)?.setColor(dotColor)
        (cameraStatusDot.background as? GradientDrawable)?.setColor(
            if (cameraActive) Color.parseColor("#10B981") else Color.parseColor("#EF4444")
        )

        startStopButton.text = if (isRunning) "Stop" else "Start"
        pauseResumeButton.text = if (isPaused) "Resume" else "Pause"

        styleChip(modeCycleChip, false)
        styleChip(recenterChip, false)
        styleChip(monitorChip, false)
        styleChip(smartScrollChip, smartScrollEnabled)
        styleChip(airMouseChip, airMouseEnabled)
        styleChip(quickSettingsButton, false)
    }

    private fun styleChip(chip: TextView, active: Boolean) {
        chip.setTextColor(if (active) Color.WHITE else Color.parseColor("#CBD5E1"))
        chip.background = buildPillDrawable(
            fillColor = if (active) Color.argb(120, 56, 189, 248) else Color.argb(38, 255, 255, 255),
            strokeColor = if (active) ACCENT_BLUE else Color.argb(56, 255, 255, 255),
            cornerRadiusDp = 12f
        )
    }

    private fun createActionButton(text: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            val py = dpToPx(6.5f).toInt()
            setPadding(dpToPx(8f).toInt(), py, dpToPx(8f).toInt(), py)
            background = buildPillDrawable(
                fillColor = Color.argb(52, 255, 255, 255),
                strokeColor = Color.argb(85, 255, 255, 255),
                cornerRadiusDp = 12f
            )
            setOnClickListener { onClick() }
        }
    }

    private fun createChipButton(text: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            val py = dpToPx(5.5f).toInt()
            setPadding(dpToPx(4f).toInt(), py, dpToPx(4f).toInt(), py)
            setOnClickListener { onClick() }
        }
    }

    private fun createBubbleLayoutParams(): LayoutParams {
        val sizePx = dpToPx(bubbleSizeDp).toInt()
        return LayoutParams(sizePx, sizePx)
    }

    private fun buildLiquidGlassDrawable(
        fillColor: Int,
        cornerRadiusDp: Float,
        topHairline: Boolean
    ): LayerDrawable {
        val radius = dpToPx(cornerRadiusDp)
        val base = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            setStroke(dpToPx(1f).toInt().coerceAtLeast(1), Color.argb(65, 255, 255, 255))
            cornerRadius = radius
        }

        if (!topHairline) {
            return LayerDrawable(arrayOf(base))
        }

        val luminousTop = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(
                Color.argb(175, 139, 92, 246),
                Color.argb(185, 56, 189, 248)
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
        }

        val innerMask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = (radius - dpToPx(1f)).coerceAtLeast(0f)
        }

        return LayerDrawable(arrayOf(luminousTop, innerMask, base)).apply {
            val hairlinePx = dpToPx(1.25f).toInt().coerceAtLeast(1)
            setLayerInset(1, hairlinePx, hairlinePx, hairlinePx, 0)
            setLayerInset(2, 0, hairlinePx, 0, 0)
        }
    }

    private fun buildPillDrawable(
        fillColor: Int,
        strokeColor: Int,
        cornerRadiusDp: Float
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fillColor)
        setStroke(dpToPx(1f).toInt().coerceAtLeast(1), strokeColor)
        cornerRadius = dpToPx(cornerRadiusDp)
    }

    private fun dpToPx(dp: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp,
        resources.displayMetrics
    )

    companion object {
        val GLASS_FILL_COLOR: Int = Color.parseColor("#E40B0B12")
        val ACCENT_PURPLE: Int = Color.parseColor("#8B5CF6")
        val ACCENT_BLUE: Int = Color.parseColor("#38BDF8")
    }
}
