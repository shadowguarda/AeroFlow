package com.aeroflow.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Lightweight translucent glass-style floating control panel (no expensive real-time blur).
 *
 * Switches smoothly between:
 * - **Bubble mode**: compact draggable circular pill with camera privacy status dot.
 * - **Expanded mode**: compact control deck with Start/Stop, Pause/Resume, Smart Scroll toggle,
 *   Air Mouse toggle, live gesture readout, active profile chip, camera indicator, and quick settings.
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
        fun onExpandedChanged(expanded: Boolean) {}
    }

    var isExpanded: Boolean = false
        private set

    private var accentColor: Int = Color.parseColor("#00BCD4")
    private var panelOpacity: Float = 0.90f
    private var bubbleSizeDp: Float = 48f

    private var isRunning: Boolean = true
    private var isPaused: Boolean = false
    private var smartScrollEnabled: Boolean = true
    private var airMouseEnabled: Boolean = false
    private var cameraActive: Boolean = false

    private val bubbleContainer: FrameLayout
    private val bubbleDot: View
    private val panelContainer: LinearLayout

    private val cameraStatusDot: View
    private val gestureReadout: TextView
    private val profileChip: TextView
    private val startStopButton: TextView
    private val pauseResumeButton: TextView
    private val smartScrollChip: TextView
    private val airMouseChip: TextView
    private val quickSettingsButton: TextView

    init {
        alpha = panelOpacity

        // --- Compact Bubble ---
        bubbleContainer = FrameLayout(context).apply {
            background = buildGlassDrawable(
                fillColor = Color.argb(215, 16, 22, 32),
                strokeColor = Color.argb(110, 255, 255, 255),
                cornerRadiusDp = 999f
            )
            elevation = dpToPx(6f)
        }
        bubbleDot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
        }
        val dotSize = dpToPx(12f).toInt()
        bubbleContainer.addView(
            bubbleDot,
            LayoutParams(dotSize, dotSize, Gravity.CENTER)
        )
        addView(bubbleContainer, createBubbleLayoutParams())

        // --- Expanded Translucent Panel ---
        panelContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padH = dpToPx(12f).toInt()
            val padV = dpToPx(10f).toInt()
            setPadding(padH, padV, padH, padV)
            background = buildGlassDrawable(
                fillColor = Color.argb(226, 15, 20, 30),
                strokeColor = Color.argb(95, 255, 255, 255),
                cornerRadiusDp = 18f
            )
            elevation = dpToPx(8f)
            visibility = View.GONE
        }

        // Header row: camera dot + title + active profile chip + collapse button
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        cameraStatusDot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#64748B"))
            }
        }
        val camDotSize = dpToPx(8f).toInt()
        headerRow.addView(
            cameraStatusDot,
            LinearLayout.LayoutParams(camDotSize, camDotSize).apply {
                marginEnd = dpToPx(6f).toInt()
            }
        )

        val titleView = TextView(context).apply {
            text = "AeroFlow"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
        }
        headerRow.addView(
            titleView,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        profileChip = TextView(context).apply {
            text = "Default"
            setTextColor(Color.parseColor("#CFE8F3"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            val px = dpToPx(7f).toInt()
            val py = dpToPx(2f).toInt()
            setPadding(px, py, px, py)
            background = buildGlassDrawable(
                fillColor = Color.argb(65, 0, 188, 212),
                strokeColor = Color.argb(120, 0, 188, 212),
                cornerRadiusDp = 99f
            )
        }
        headerRow.addView(
            profileChip,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpToPx(6f).toInt()
            }
        )

        val collapseButton = TextView(context).apply {
            text = "×"
            setTextColor(Color.parseColor("#B0BEC5"))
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
            setPadding(0, dpToPx(6f).toInt(), 0, dpToPx(8f).toInt())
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

        // Secondary toggles row: Smart Scroll, Air Mouse, Settings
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
                marginEnd = dpToPx(4f).toInt()
            }
        )
        togglesRow.addView(
            airMouseChip,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpToPx(4f).toInt()
            }
        )
        togglesRow.addView(
            quickSettingsButton,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        panelContainer.addView(togglesRow)

        val panelWidth = dpToPx(220f).toInt()
        addView(
            panelContainer,
            LayoutParams(panelWidth, LayoutParams.WRAP_CONTENT)
        )

        refreshVisualState()
    }

    fun setExpanded(expanded: Boolean) {
        if (isExpanded == expanded) return
        isExpanded = expanded
        bubbleContainer.visibility = if (expanded) View.GONE else View.VISIBLE
        panelContainer.visibility = if (expanded) View.VISIBLE else View.GONE
        callbacks.onExpandedChanged(expanded)
    }

    fun toggleExpanded() {
        setExpanded(!isExpanded)
    }

    fun updateStyle(opacity: Float, bubbleSizeDp: Float, accentColor: Int = this.accentColor) {
        this.panelOpacity = opacity.coerceIn(0.35f, 1.0f)
        this.bubbleSizeDp = bubbleSizeDp.coerceIn(36f, 76f)
        this.accentColor = accentColor
        alpha = this.panelOpacity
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
            !isRunning -> Color.parseColor("#94A3B8")
            isPaused -> Color.parseColor("#F59E0B")
            cameraActive -> Color.parseColor("#10B981")
            else -> accentColor
        }
        (bubbleDot.background as? GradientDrawable)?.setColor(dotColor)
        (cameraStatusDot.background as? GradientDrawable)?.setColor(
            if (cameraActive) Color.parseColor("#10B981") else Color.parseColor("#64748B")
        )

        startStopButton.text = if (isRunning) "Stop" else "Start"
        pauseResumeButton.text = if (isPaused) "Resume" else "Pause"

        styleChip(smartScrollChip, smartScrollEnabled)
        styleChip(airMouseChip, airMouseEnabled)
        styleChip(quickSettingsButton, false)
    }

    private fun styleChip(chip: TextView, active: Boolean) {
        chip.setTextColor(if (active) Color.WHITE else Color.parseColor("#CBD5E1"))
        chip.background = buildGlassDrawable(
            fillColor = if (active) Color.argb(140, 0, 188, 212) else Color.argb(70, 255, 255, 255),
            strokeColor = if (active) accentColor else Color.argb(60, 255, 255, 255),
            cornerRadiusDp = 10f
        )
    }

    private fun createActionButton(text: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            val py = dpToPx(6f).toInt()
            setPadding(dpToPx(6f).toInt(), py, dpToPx(6f).toInt(), py)
            background = buildGlassDrawable(
                fillColor = Color.argb(95, 255, 255, 255),
                strokeColor = Color.argb(90, 255, 255, 255),
                cornerRadiusDp = 12f
            )
            setOnClickListener { onClick() }
        }
    }

    private fun createChipButton(text: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            gravity = Gravity.CENTER
            val py = dpToPx(5f).toInt()
            setPadding(dpToPx(4f).toInt(), py, dpToPx(4f).toInt(), py)
            setOnClickListener { onClick() }
        }
    }

    private fun createBubbleLayoutParams(): LayoutParams {
        val sizePx = dpToPx(bubbleSizeDp).toInt()
        return LayoutParams(sizePx, sizePx)
    }

    private fun buildGlassDrawable(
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
}
