/*
 * Adapted from qpst4/XGesture (AGPL-3.0)
 * Source: OhoQuickToolsPanel.kt
 * Upstream commit: 4a9e8e16bc5a7e2bea10947d7c7f4f8b860acf8d
 *
 * Re-implemented as a lightweight Android View card (no Compose window hosting overhead)
 * using AMOLED Liquid Glass styling (#0D0E13 base, subtle top-edge highlight, #8B5CF6 / #38BDF8 accents).
 */
package com.aeroflow.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.aeroflow.core.model.MediaNowPlaying
import com.aeroflow.core.model.TrackingMode
import kotlin.math.roundToInt

/**
 * Draggable AMOLED Liquid Glass Quick Tools card overlay.
 * Provides Volume/Brightness sliders, Media Play/Pause/Seek, Quick Screenshot,
 * Tracker mode switcher (`Hand` / `Head` / `Face` / `Pose` / `Fusion`), and Air Mouse toggle.
 */
@SuppressLint("ViewConstructor")
class QuickToolsOverlayView(
    context: Context,
    private val callbacks: QuickToolsCallbacks,
    private val onDragBy: (dxPx: Int, dyPx: Int) -> Unit = { _, _ -> }
) : LinearLayout(context) {

    val panelState = QuickToolsPanelState(context) {
        post { renderState() }
    }

    private val volumeBar: SeekBar
    private val volumeLabel: TextView
    private val brightnessBar: SeekBar
    private val brightnessLabel: TextView
    private val mediaTitleView: TextView
    private val mediaPlayBtn: TextView
    private val seekBackBtn: TextView
    private val seekFwdBtn: TextView
    private val airMouseBtn: TextView
    private val modeButtons = mutableMapOf<TrackingMode, TextView>()

    private var updatingSliders = false
    private var lastTouchRawX = 0f
    private var lastTouchRawY = 0f

    init {
        orientation = VERTICAL
        val pad = dp(14)
        setPadding(pad, dp(10), pad, pad)
        background = createGlassCardBackground()
        elevation = dp(12).toFloat()

        // Drag header
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(8))
        }
        val title = TextView(context).apply {
            text = "Quick Tools"
            setTextColor(COLOR_TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            background = createPillBackground(Color.parseColor("#22FFFFFF"), Color.parseColor("#33FFFFFF"))
            val s = dp(28)
            layoutParams = LayoutParams(s, s)
            setOnClickListener { callbacks.onClose() }
        }
        header.addView(title)
        header.addView(closeBtn)
        header.setOnTouchListener { _, event -> handleHeaderDrag(event) }
        addView(header)

        // Volume slider
        volumeLabel = createSectionLabel("Volume")
        addView(volumeLabel)
        volumeBar = SeekBar(context).apply {
            max = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser && !updatingSliders) {
                        panelState.setVolumeFraction(progress / 100f, previewOnly = true)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val p = seekBar?.progress ?: return
                    panelState.setVolumeFraction(p / 100f, previewOnly = false)
                }
            })
        }
        addView(volumeBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })

        // Brightness slider
        brightnessLabel = createSectionLabel("Brightness")
        addView(brightnessLabel)
        brightnessBar = SeekBar(context).apply {
            max = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser && !updatingSliders) {
                        panelState.setBrightnessFraction(progress / 100f, previewOnly = true)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val p = seekBar?.progress ?: return
                    panelState.setBrightnessFraction(p / 100f, previewOnly = false)
                }
            })
        }
        addView(brightnessBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Media now-playing + seek row
        mediaTitleView = TextView(context).apply {
            text = "No active media"
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        addView(mediaTitleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })

        val mediaRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        seekBackBtn = createActionChip("-10s") {
            callbacks.onMediaSeekBackward(panelState.mediaSeekStepSeconds)
        }
        mediaPlayBtn = createActionChip("Play / Pause", highlighted = true) {
            callbacks.onMediaPlayPause()
        }
        seekFwdBtn = createActionChip("+10s") {
            callbacks.onMediaSeekForward(panelState.mediaSeekStepSeconds)
        }
        mediaRow.addView(seekBackBtn, chipParams(weight = 1f, endMargin = dp(6)))
        mediaRow.addView(mediaPlayBtn, chipParams(weight = 1.4f, endMargin = dp(6)))
        mediaRow.addView(seekFwdBtn, chipParams(weight = 1f, endMargin = 0))
        addView(mediaRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Tracker mode switcher
        addView(createSectionLabel("Tracker Mode"))
        val modeRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        val modes = listOf(
            TrackingMode.HAND to "Hand",
            TrackingMode.HEAD to "Head",
            TrackingMode.FACE_EXPRESSION to "Face",
            TrackingMode.POSE to "Pose",
            TrackingMode.FUSION to "Fusion"
        )
        modes.forEachIndexed { idx, (mode, label) ->
            val btn = createActionChip(label) {
                panelState.updateTrackingMode(mode)
                callbacks.onSelectTrackingMode(mode)
            }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            }
            modeButtons[mode] = btn
            modeRow.addView(
                btn,
                chipParams(weight = 1f, endMargin = if (idx < modes.lastIndex) dp(4) else 0)
            )
        }
        addView(modeRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
            bottomMargin = dp(10)
        })

        // Quick actions row (Screenshot + Air Mouse toggle)
        val quickRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        val screenshotBtn = createActionChip("Screenshot") {
            callbacks.onQuickScreenshot()
        }
        airMouseBtn = createActionChip("Air Mouse: OFF") {
            callbacks.onToggleAirMouse()
        }
        quickRow.addView(screenshotBtn, chipParams(weight = 1f, endMargin = dp(6)))
        quickRow.addView(airMouseBtn, chipParams(weight = 1f, endMargin = 0))
        addView(quickRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        renderState()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        panelState.startLiveSync()
    }

    override fun onDetachedFromWindow() {
        panelState.stopLiveSync()
        super.onDetachedFromWindow()
    }

    fun updateNowPlaying(media: MediaNowPlaying) {
        panelState.updateNowPlaying(media)
    }

    fun updateAirMouseEnabled(enabled: Boolean) {
        panelState.updateAirMouseEnabled(enabled)
    }

    fun updateTrackingMode(mode: TrackingMode) {
        panelState.updateTrackingMode(mode)
    }

    fun updateMediaSeekStepSeconds(seconds: Int) {
        panelState.updateMediaSeekStepSeconds(seconds)
    }

    private fun renderState() {
        updatingSliders = true
        val volPct = (panelState.volumeFraction * 100f).roundToInt().coerceIn(0, 100)
        volumeBar.progress = volPct
        volumeLabel.text = "Volume  $volPct%"

        val briPct = (panelState.brightnessFraction * 100f).roundToInt().coerceIn(0, 100)
        brightnessBar.progress = briPct
        brightnessLabel.text = if (panelState.canWriteSettings) {
            "Brightness  $briPct%"
        } else {
            "Brightness  (Grant Modify Settings)"
        }
        updatingSliders = false

        val media = panelState.nowPlaying
        mediaTitleView.text = if (media.hasSession && media.title.isNotBlank()) {
            if (media.artist.isNotBlank()) "${media.title} · ${media.artist}" else media.title
        } else if (media.listenerGranted) {
            "No active media session"
        } else {
            "Media keys fallback active"
        }
        mediaPlayBtn.text = if (media.isPlaying) "Pause" else "Play"
        val step = panelState.mediaSeekStepSeconds
        seekBackBtn.text = "-${step}s"
        seekFwdBtn.text = "+${step}s"

        airMouseBtn.text = if (panelState.airMouseEnabled) "Air Mouse: ON" else "Air Mouse: OFF"
        airMouseBtn.background = if (panelState.airMouseEnabled) {
            createPillBackground(Color.parseColor("#3838BDF8"), COLOR_ACCENT_BLUE)
        } else {
            createPillBackground(COLOR_CHIP_BG, COLOR_CHIP_BORDER)
        }

        modeButtons.forEach { (mode, btn) ->
            val selected = mode == panelState.trackingMode
            btn.background = if (selected) {
                createPillBackground(Color.parseColor("#448B5CF6"), COLOR_ACCENT_PURPLE)
            } else {
                createPillBackground(COLOR_CHIP_BG, COLOR_CHIP_BORDER)
            }
            btn.setTextColor(if (selected) COLOR_TEXT_PRIMARY else COLOR_TEXT_SECONDARY)
        }
    }

    private fun handleHeaderDrag(event: MotionEvent): Boolean {
        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchRawX = event.rawX
                lastTouchRawY = event.rawY
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - lastTouchRawX).roundToInt()
                val dy = (event.rawY - lastTouchRawY).roundToInt()
                if (dx != 0 || dy != 0) {
                    lastTouchRawX = event.rawX
                    lastTouchRawY = event.rawY
                    onDragBy(dx, dy)
                }
                true
            }
            else -> false
        }
    }

    private fun createSectionLabel(label: String): TextView = TextView(context).apply {
        text = label
        setTextColor(COLOR_TEXT_SECONDARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun createActionChip(
        label: String,
        highlighted: Boolean = false,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(8), dp(8), dp(8), dp(8))
        background = if (highlighted) {
            createPillBackground(Color.parseColor("#3D8B5CF6"), COLOR_ACCENT_PURPLE)
        } else {
            createPillBackground(COLOR_CHIP_BG, COLOR_CHIP_BORDER)
        }
        setOnClickListener { onClick() }
    }

    private fun chipParams(weight: Float, endMargin: Int): LayoutParams =
        LayoutParams(0, LayoutParams.WRAP_CONTENT, weight).apply {
            this.marginEnd = endMargin
        }

    private fun createGlassCardBackground(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(
            Color.parseColor("#EB151621"),
            Color.parseColor("#F2090A10")
        )
    ).apply {
        cornerRadius = dp(22).toFloat()
        setStroke(dp(1), Color.parseColor("#33FFFFFF"))
    }

    private fun createPillBackground(fillColor: Int, strokeColor: Int): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(fillColor)
            setStroke(dp(1), strokeColor)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private val COLOR_TEXT_PRIMARY = Color.parseColor("#F8FAFC")
        private val COLOR_TEXT_SECONDARY = Color.parseColor("#94A3B8")
        private val COLOR_ACCENT_PURPLE = Color.parseColor("#8B5CF6")
        private val COLOR_ACCENT_BLUE = Color.parseColor("#38BDF8")
        private val COLOR_CHIP_BG = Color.parseColor("#1AFFFFFF")
        private val COLOR_CHIP_BORDER = Color.parseColor("#2AFFFFFF")
    }
}
