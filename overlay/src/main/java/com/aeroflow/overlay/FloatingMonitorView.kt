package com.aeroflow.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Draggable, resizable floating live camera mini-monitor overlay.
 *
 * Hosts a single shared CameraX preview view via [attachPreviewView] (so no second camera
 * is ever opened), renders an unmistakable red/green camera-active privacy dot, supports
 * 3 snap sizes (`Small`, `Medium`, `Large`), adjustable opacity, auto-dim when idle,
 * one-tap Expand to Fullscreen, and instant Close.
 */
class FloatingMonitorView(
    context: Context,
    private val callbacks: MonitorCallbacks
) : FrameLayout(context) {

    enum class MonitorSize(val widthDp: Float, val heightDp: Float, val label: String) {
        SMALL(112f, 150f, "S"),
        MEDIUM(156f, 210f, "M"),
        LARGE(208f, 280f, "L");

        companion object {
            fun fromIndex(index: Int): MonitorSize =
                entries.getOrElse(index.coerceIn(0, entries.lastIndex)) { MEDIUM }
        }
    }

    interface MonitorCallbacks {
        fun onExpandFullscreen()
        fun onClose()
        fun onSizeChanged(sizeIndex: Int) {}
    }

    private var currentSize: MonitorSize = MonitorSize.MEDIUM
    private var configuredOpacity: Float = 0.92f
    private var isDimmed: Boolean = false
    private var isCameraActive: Boolean = false

    val previewContainer: FrameLayout
    private val cardRoot: FrameLayout
    private val privacyDot: View
    private val modeBadge: TextView
    private val sizeCycleButton: TextView

    init {
        cardRoot = FrameLayout(context).apply {
            background = buildLiquidGlassFrame()
            elevation = dpToPx(12f)
            clipToOutline = true
        }

        previewContainer = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#050509"))
        }
        cardRoot.addView(
            previewContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        // Subtle placeholder text shown before the shared PreviewView is attached
        val waitingLabel = TextView(context).apply {
            text = "Live Feed"
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            gravity = Gravity.CENTER
            tag = PLACEHOLDER_TAG
        }
        previewContainer.addView(
            waitingLabel,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )

        // Top HUD row: privacy dot + mode badge + close button
        val topHud = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = dpToPx(6f).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(180, 0, 0, 0), Color.TRANSPARENT)
            )
        }

        privacyDot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COLOR_PRIVACY_OFF)
                setStroke(dpToPx(1f).toInt().coerceAtLeast(1), Color.argb(180, 255, 255, 255))
            }
        }
        val dotPx = dpToPx(9f).toInt()
        topHud.addView(
            privacyDot,
            LinearLayout.LayoutParams(dotPx, dotPx).apply {
                marginEnd = dpToPx(5f).toInt()
            }
        )

        modeBadge = TextView(context).apply {
            text = "H"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setTypeface(typeface, Typeface.BOLD)
            val px = dpToPx(5f).toInt()
            val py = dpToPx(1.5f).toInt()
            setPadding(px, py, px, py)
            background = buildPillDrawable(
                fillColor = Color.argb(115, 139, 92, 246),
                strokeColor = Color.argb(160, 56, 189, 248)
            )
        }
        topHud.addView(modeBadge)

        topHud.addView(
            View(context),
            LinearLayout.LayoutParams(0, 1, 1f)
        )

        val closeButton = createOverlayIconButton("×") {
            callbacks.onClose()
        }
        topHud.addView(closeButton)

        cardRoot.addView(
            topHud,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP)
        )

        // Bottom HUD row: size snap cycle (S/M/L) + expand fullscreen button
        val bottomHud = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = dpToPx(6f).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                intArrayOf(Color.argb(180, 0, 0, 0), Color.TRANSPARENT)
            )
        }

        sizeCycleButton = createOverlayIconButton(currentSize.label) {
            val nextIndex = (currentSize.ordinal + 1) % MonitorSize.entries.size
            setMonitorSize(nextIndex)
            callbacks.onSizeChanged(nextIndex)
        }
        bottomHud.addView(sizeCycleButton)

        bottomHud.addView(
            View(context),
            LinearLayout.LayoutParams(0, 1, 1f)
        )

        val expandButton = createOverlayIconButton("⤢") {
            callbacks.onExpandFullscreen()
        }
        bottomHud.addView(expandButton)

        cardRoot.addView(
            bottomHud,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        )

        addView(cardRoot, createSizeParams(currentSize))
        alpha = configuredOpacity
    }

    fun attachPreviewView(previewView: View) {
        (previewView.parent as? ViewGroup)?.removeView(previewView)
        previewContainer.removeAllViews()
        previewContainer.addView(
            previewView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun clearPreviewView() {
        previewContainer.removeAllViews()
    }

    fun setMonitorSize(sizeIndex: Int) {
        currentSize = MonitorSize.fromIndex(sizeIndex)
        sizeCycleButton.text = currentSize.label
        cardRoot.layoutParams = createSizeParams(currentSize)
        requestLayout()
    }

    fun setMonitorOpacity(opacity: Float) {
        configuredOpacity = opacity.coerceIn(0.30f, 1.0f)
        if (!isDimmed) {
            alpha = configuredOpacity
        }
    }

    fun setDimmed(dimmed: Boolean) {
        if (isDimmed == dimmed) return
        isDimmed = dimmed
        val targetAlpha = if (dimmed) (configuredOpacity * 0.48f).coerceAtLeast(0.25f) else configuredOpacity
        animate().alpha(targetAlpha).setDuration(220L).start()
    }

    fun setCameraActive(active: Boolean) {
        isCameraActive = active
        val dotColor = if (active) COLOR_PRIVACY_ACTIVE else COLOR_PRIVACY_OFF
        (privacyDot.background as? GradientDrawable)?.setColor(dotColor)
    }

    fun setModeShortCode(shortCode: String) {
        modeBadge.text = shortCode.ifBlank { "H" }
    }

    private fun createOverlayIconButton(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            val sizePx = dpToPx(24f).toInt()
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            background = buildPillDrawable(
                fillColor = Color.argb(145, 11, 11, 18),
                strokeColor = Color.argb(120, 255, 255, 255)
            )
            setOnClickListener { onClick() }
        }
    }

    private fun createSizeParams(size: MonitorSize): LayoutParams = LayoutParams(
        dpToPx(size.widthDp).toInt(),
        dpToPx(size.heightDp).toInt()
    )

    private fun buildLiquidGlassFrame(): LayerDrawable {
        val radius = dpToPx(16f)
        val border = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.argb(190, 139, 92, 246),
                Color.argb(190, 56, 189, 248)
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
        }
        val inner = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.parseColor("#E60B0B12"))
            cornerRadius = (radius - dpToPx(1.2f)).coerceAtLeast(0f)
        }
        return LayerDrawable(arrayOf(border, inner)).apply {
            val inset = dpToPx(1.25f).toInt().coerceAtLeast(1)
            setLayerInset(1, inset, inset, inset, inset)
        }
    }

    private fun buildPillDrawable(fillColor: Int, strokeColor: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            setStroke(dpToPx(1f).toInt().coerceAtLeast(1), strokeColor)
            cornerRadius = dpToPx(99f)
        }

    private fun dpToPx(dp: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp,
        resources.displayMetrics
    )

    companion object {
        private const val PLACEHOLDER_TAG = "monitor_placeholder"
        val COLOR_PRIVACY_ACTIVE: Int = Color.parseColor("#10B981")
        val COLOR_PRIVACY_OFF: Int = Color.parseColor("#EF4444")
    }
}
