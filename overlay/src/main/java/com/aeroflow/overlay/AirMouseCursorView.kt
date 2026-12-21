package com.aeroflow.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator

enum class CursorStyle {
    DOT,
    RING,
    CROSSHAIR
}

/**
 * Lightweight, GPU-friendly Air Mouse cursor overlay view.
 *
 * Supports DOT, RING, and CROSSHAIR styles, customizable size/color/opacity,
 * and a smooth ring-pulse feedback animation on pinch click or drag.
 */
class AirMouseCursorView(context: Context) : View(context) {

    var cursorStyle: CursorStyle = CursorStyle.RING
        set(value) {
            field = value
            invalidate()
        }

    var cursorSizeDp: Float = 22f
        set(value) {
            field = value.coerceIn(12f, 56f)
            requestLayout()
            invalidate()
        }

    var accentColor: Int = Color.parseColor("#00BCD4")
        set(value) {
            field = value
            updatePaints()
            invalidate()
        }

    var cursorOpacity: Float = 0.90f
        set(value) {
            field = value.coerceIn(0.2f, 1.0f)
            alpha = field
        }

    private var isPinching: Boolean = false
    private var isDragging: Boolean = false
    private var pulseProgress: Float = 0f
    private var dwellProgress: Float = 0f
    private var pulseAnimator: ValueAnimator? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val outerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val dwellArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    init {
        isClickable = false
        isFocusable = false
        alpha = cursorOpacity
        updatePaints()
    }

    private fun updatePaints() {
        val activeColor = if (isDragging) Color.parseColor("#10B981") else accentColor
        fillPaint.color = activeColor
        strokePaint.color = activeColor
        strokePaint.strokeWidth = dpToPx(2.2f)
        outerHaloPaint.color = Color.argb(120, Color.red(activeColor), Color.green(activeColor), Color.blue(activeColor))
        outerHaloPaint.strokeWidth = dpToPx(1.8f)
        dwellArcPaint.color = Color.WHITE
        dwellArcPaint.strokeWidth = dpToPx(2.0f)
    }

    fun setPinchActive(pinching: Boolean, dragging: Boolean) {
        val stateChanged = (isPinching != pinching) || (isDragging != dragging)
        if (!stateChanged) return
        val justPinched = pinching && !isPinching
        isPinching = pinching
        isDragging = dragging
        updatePaints()
        if (justPinched) {
            triggerPinchPulse()
        } else {
            invalidate()
        }
    }

    fun setDwellProgress(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        if (dwellProgress != clamped) {
            dwellProgress = clamped
            invalidate()
        }
    }

    fun triggerPinchPulse() {
        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                pulseProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Reserve extra space around cursor for the click pulse ring.
        val sizePx = dpToPx(cursorSizeDp * 2.2f).toInt().coerceAtLeast(48)
        setMeasuredDimension(sizePx, sizePx)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val baseRadius = dpToPx(cursorSizeDp * 0.5f)
        val scale = if (isPinching || isDragging) 0.86f else 1.0f
        val radius = baseRadius * scale

        // Optional click/drag pulse ring
        if (pulseProgress > 0f && pulseProgress < 1f) {
            val pulseRadius = baseRadius * (1.0f + pulseProgress * 1.1f)
            outerHaloPaint.alpha = ((1f - pulseProgress) * 200f).toInt().coerceIn(0, 255)
            canvas.drawCircle(cx, cy, pulseRadius, outerHaloPaint)
        }

        // Core cursor style
        when (cursorStyle) {
            CursorStyle.DOT -> {
                canvas.drawCircle(cx, cy, radius * 0.45f, fillPaint)
                strokePaint.color = Color.argb(190, 255, 255, 255)
                strokePaint.strokeWidth = dpToPx(1.5f)
                canvas.drawCircle(cx, cy, radius * 0.45f, strokePaint)
                updatePaints()
            }
            CursorStyle.RING -> {
                fillPaint.alpha = if (isPinching || isDragging) 140 else 55
                canvas.drawCircle(cx, cy, radius * 0.72f, fillPaint)
                fillPaint.alpha = 255
                canvas.drawCircle(cx, cy, radius * 0.72f, strokePaint)
                canvas.drawCircle(cx, cy, dpToPx(2.8f), fillPaint)
            }
            CursorStyle.CROSSHAIR -> {
                val arm = radius * 0.9f
                val gap = dpToPx(3.5f)
                canvas.drawLine(cx - arm, cy, cx - gap, cy, strokePaint)
                canvas.drawLine(cx + gap, cy, cx + arm, cy, strokePaint)
                canvas.drawLine(cx, cy - arm, cx, cy - gap, strokePaint)
                canvas.drawLine(cx, cy + gap, cx, cy + arm, strokePaint)
                canvas.drawCircle(cx, cy, dpToPx(2.0f), fillPaint)
            }
        }

        // Dwell-click progress arc
        if (dwellProgress > 0.02f) {
            val arcR = radius * 0.95f
            canvas.drawArc(
                cx - arcR,
                cy - arcR,
                cx + arcR,
                cy + arcR,
                -90f,
                360f * dwellProgress,
                false,
                dwellArcPaint
            )
        }
    }

    override fun onDetachedFromWindow() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        super.onDetachedFromWindow()
    }

    private fun dpToPx(dp: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp,
        resources.displayMetrics
    )
}
