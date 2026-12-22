package com.aeroflow.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.aeroflow.core.cursor.CursorPainter

typealias CursorStyle = com.aeroflow.core.model.CursorStyle

/**
 * Air Mouse cursor overlay view. By default it is a small window drawn around its center; when the
 * trail is on, the window covers the screen and the pointer is drawn at [setAnchor].
 */
class AirMouseCursorView(context: Context) : View(context) {

    var cursorStyle: CursorStyle = CursorStyle.ARROW
        set(value) {
            field = value
            invalidate()
        }

    var cursorSizeDp: Float = 22f
        set(value) {
            field = value.coerceIn(12f, 56f)
            invalidate()
        }

    var accentColor: Int = Color.parseColor("#38BDF8")
        set(value) {
            field = value
            invalidate()
        }

    var cursorOpacity: Float = 0.92f
        set(value) {
            field = value.coerceIn(0.2f, 1.0f)
            alpha = field
        }

    var glowEnabled: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var clickAnimationEnabled: Boolean = true

    var trailEnabled: Boolean = false
        set(value) {
            field = value
            if (!value) trail.clear()
            invalidate()
        }

    var customBitmap: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }

    private val painter = CursorPainter(resources.displayMetrics.density)
    private val trail = ArrayDeque<Triple<Float, Float, Long>>()
    private var anchorX: Float? = null
    private var anchorY: Float? = null
    private var isPinching = false
    private var isDragging = false
    private var pulseProgress = 0f
    private var dwellProgress = 0f
    private var pulseAnimator: ValueAnimator? = null

    init {
        isClickable = false
        isFocusable = false
        alpha = cursorOpacity
    }

    /** Side length of the small (non-trail) window, big enough for the pointer and click ring. */
    fun windowExtentPx(): Int =
        (cursorSizeDp * 3.4f * resources.displayMetrics.density).toInt().coerceAtLeast(64)

    /** Hotspot position inside the view, or null to use the view center. */
    fun setAnchor(x: Float?, y: Float?) {
        anchorX = x
        anchorY = y
        if (trailEnabled && x != null && y != null) {
            trail.addLast(Triple(x, y, SystemClock.uptimeMillis()))
            while (trail.size > MAX_TRAIL_POINTS) trail.removeFirst()
        }
        invalidate()
    }

    fun setPinchActive(pinching: Boolean, dragging: Boolean) {
        if (isPinching == pinching && isDragging == dragging) return
        val justPinched = pinching && !isPinching
        isPinching = pinching
        isDragging = dragging
        if (justPinched && clickAnimationEnabled) triggerPinchPulse() else invalidate()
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
            duration = 260L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                pulseProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val x = anchorX ?: (width * 0.5f)
        val y = anchorY ?: (height * 0.5f)
        val color = if (isDragging) DRAG_COLOR else accentColor

        if (trailEnabled) {
            val now = SystemClock.uptimeMillis()
            while (trail.isNotEmpty() && now - trail.first().third > TRAIL_LIFETIME_MS) trail.removeFirst()
            trail.forEach { (tx, ty, time) ->
                val strength = 1f - (now - time).toFloat() / TRAIL_LIFETIME_MS
                painter.drawTrailDot(canvas, tx, ty, cursorSizeDp, color, strength)
            }
            if (trail.isNotEmpty()) postInvalidateOnAnimation()
        }

        painter.draw(
            canvas, x, y, cursorSizeDp, color, cursorStyle,
            glow = glowEnabled,
            pressed = isPinching || isDragging,
            pulse = pulseProgress,
            dwell = dwellProgress,
            custom = customBitmap
        )
    }

    override fun onDetachedFromWindow() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        trail.clear()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val MAX_TRAIL_POINTS = 24
        const val TRAIL_LIFETIME_MS = 280L
        val DRAG_COLOR: Int = Color.parseColor("#10B981")
    }
}
