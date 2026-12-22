package com.aeroflow.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.aeroflow.core.model.CursorSkin
import com.aeroflow.core.model.CustomCursorShape

enum class CursorStyle {
    DOT,
    RING,
    CROSSHAIR,
    NEON,
    ARROW,
    CUSTOM;

    fun toCursorSkin(): CursorSkin = when (this) {
        NEON -> CursorSkin.NEON_RING
        DOT -> CursorSkin.MINIMAL_DOT
        CROSSHAIR -> CursorSkin.PRECISION_CROSSHAIR
        RING -> CursorSkin.GLASS_POINTER
        ARROW -> CursorSkin.CLASSIC_ARROW
        CUSTOM -> CursorSkin.CUSTOM
    }

    companion object {
        fun fromCursorSkin(skin: CursorSkin): CursorStyle = when (skin) {
            CursorSkin.NEON_RING -> NEON
            CursorSkin.MINIMAL_DOT -> DOT
            CursorSkin.PRECISION_CROSSHAIR -> CROSSHAIR
            CursorSkin.GLASS_POINTER -> RING
            CursorSkin.CLASSIC_ARROW -> ARROW
            CursorSkin.CUSTOM -> CUSTOM
        }
    }
}

/**
 * Lightweight, GPU-friendly Pro Air Mouse cursor overlay view.
 *
 * Supports all 4 [CursorSkin] presets:
 * - [CursorSkin.NEON_RING] (`#8B5CF6` outer glow + `#38BDF8` core dot)
 * - [CursorSkin.MINIMAL_DOT] (clean crisp dot with subtle rim)
 * - [CursorSkin.PRECISION_CROSSHAIR] (high-precision targeting reticle)
 * - [CursorSkin.GLASS_POINTER] (frosted AMOLED glass ring with specular rim)
 *
 * Also renders:
 * - Live pinch-progress ring & dwell-click arc
 * - Click ripple burst animation
 * - Primitive zero-allocation swipe trail from [TrailRingBuffer]
 *
 * Guarantees **ZERO heap allocations inside [onDraw]**.
 */
class AirMouseCursorView(context: Context) : View(context) {

    var cursorSkin: CursorSkin = CursorSkin.NEON_RING
        set(value) {
            field = value
            cursorStyleBacking = CursorStyle.fromCursorSkin(value)
            invalidate()
        }

    var cursorStyle: CursorStyle
        get() = cursorStyleBacking
        set(value) {
            cursorStyleBacking = value
            cursorSkin = value.toCursorSkin()
        }

    private var cursorStyleBacking: CursorStyle = CursorStyle.NEON

    var cursorSizeDp: Float = 22f
        set(value) {
            field = value.coerceIn(12f, 56f)
            cachedBaseRadiusPx = dpToPx(field * 0.5f)
            requestLayout()
            invalidate()
        }

    var accentColor: Int = NEON_BLUE
        set(value) {
            field = value
            updatePaints()
            invalidate()
        }

    var cursorOpacity: Float = 0.92f
        set(value) {
            field = value.coerceIn(0.2f, 1.0f)
            alpha = field
        }

    var trailEnabled: Boolean = true
    var glowEnabled: Boolean = true
        set(value) {
            field = value
            invalidate()
        }
    var clickAnimationEnabled: Boolean = true
    var customShape: CustomCursorShape = CustomCursorShape.POINTER
        set(value) {
            field = value
            invalidate()
        }
    var trailBuffer: TrailRingBuffer? = null
    private var viewScreenOriginX: Float = 0f
    private var viewScreenOriginY: Float = 0f

    private val cursorPath = android.graphics.Path()
    private val arrowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#EE050608")
        strokeWidth = dpToPx(2.2f)
    }
    private val arrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private var isPinching: Boolean = false
    private var isDragging: Boolean = false
    private var pinchProgress: Float = 0f
    private var pulseProgress: Float = 0f
    private var dwellProgress: Float = 0f
    private var pulseAnimator: ValueAnimator? = null

    // Cached dimensions (avoids dpToPx conversions inside onDraw)
    private val density: Float = resources.displayMetrics.density
    private var cachedBaseRadiusPx: Float = dpToPx(11f)
    private val stroke15Px: Float = dpToPx(1.5f)
    private val stroke18Px: Float = dpToPx(1.8f)
    private val stroke20Px: Float = dpToPx(2.0f)
    private val stroke32Px: Float = dpToPx(3.2f)
    private val stroke55Px: Float = dpToPx(5.5f)
    private val gap35Px: Float = dpToPx(3.5f)
    private val dot20Px: Float = dpToPx(2.0f)
    private val dot28Px: Float = dpToPx(2.8f)
    private val dot29Px: Float = dpToPx(2.9f)
    private val dot54Px: Float = dpToPx(5.4f)
    private val trailBaseWidthPx: Float = dpToPx(3.0f)

    private val arcRect = RectF()

    // --- Hoisted Paints (ZERO allocations in onDraw) ---
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val whiteRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = WHITE_RIM_190
        strokeWidth = stroke15Px
    }
    private val glassFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = GLASS_FILL_COLOR
    }
    private val glassRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = GLASS_RIM_COLOR
        strokeWidth = stroke15Px
    }
    private val outerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val neonGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val neonCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val dwellArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
        strokeWidth = stroke20Px
    }
    private val pinchArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = NEON_BLUE
        strokeWidth = stroke20Px
    }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = NEON_PURPLE
    }

    init {
        isClickable = false
        isFocusable = false
        alpha = cursorOpacity
        updatePaints()
    }

    private fun updatePaints() {
        val activeColor = if (isDragging) DRAG_EMERALD else accentColor
        fillPaint.color = activeColor
        strokePaint.color = activeColor
        strokePaint.strokeWidth = dpToPx(2.2f)
        outerHaloPaint.color = Color.argb(
            120,
            Color.red(activeColor),
            Color.green(activeColor),
            Color.blue(activeColor)
        )
        outerHaloPaint.strokeWidth = stroke18Px

        neonGlowPaint.color = if (isDragging) DRAG_EMERALD else NEON_PURPLE
        neonCorePaint.color = if (isDragging) Color.WHITE else NEON_BLUE
        pinchArcPaint.color = if (isDragging) DRAG_EMERALD else NEON_BLUE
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

    fun setPinchProgress(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        if (pinchProgress != clamped) {
            pinchProgress = clamped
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

    fun setScreenOrigin(originX: Float, originY: Float) {
        viewScreenOriginX = originX
        viewScreenOriginY = originY
    }

    fun triggerPinchPulse() {
        if (!clickAnimationEnabled) return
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

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val sizePx = dpToPx(cursorSizeDp * 2.6f).toInt().coerceAtLeast(56)
        setMeasuredDimension(sizePx, sizePx)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val baseRadius = cachedBaseRadiusPx
        val scale = if (isPinching || isDragging) 0.86f else 1.0f
        val radius = baseRadius * scale

        // Optional primitive swipe trail (relative to view origin)
        if (trailEnabled) {
            val buffer = trailBuffer
            if (buffer != null && buffer.size >= 2) {
                val count = buffer.size
                for (i in 1 until count) {
                    val t = i.toFloat() / count.toFloat()
                    trailPaint.alpha = (t * 130f).toInt().coerceIn(0, 255)
                    trailPaint.strokeWidth = trailBaseWidthPx * t
                    val x0 = buffer.getX(i - 1) - viewScreenOriginX
                    val y0 = buffer.getY(i - 1) - viewScreenOriginY
                    val x1 = buffer.getX(i) - viewScreenOriginX
                    val y1 = buffer.getY(i) - viewScreenOriginY
                    canvas.drawLine(x0, y0, x1, y1, trailPaint)
                }
            }
        }

        // Click ripple burst ring
        if (clickAnimationEnabled && pulseProgress > 0f && pulseProgress < 1f) {
            val pulseRadius = baseRadius * (1.0f + pulseProgress * 1.25f)
            outerHaloPaint.alpha = ((1f - pulseProgress) * 215f).toInt().coerceIn(0, 255)
            canvas.drawCircle(cx, cy, pulseRadius, outerHaloPaint)
        }

        when (cursorSkin) {
            CursorSkin.MINIMAL_DOT -> {
                val r = radius * 0.45f
                canvas.drawCircle(cx, cy, r, fillPaint)
                canvas.drawCircle(cx, cy, r, whiteRimPaint)
            }
            CursorSkin.GLASS_POINTER -> {
                val r = radius * 0.78f
                canvas.drawCircle(cx, cy, r, glassFillPaint)
                canvas.drawCircle(cx, cy, r, glassRimPaint)
                fillPaint.alpha = if (isPinching || isDragging) 200 else 135
                canvas.drawCircle(cx, cy, r * 0.52f, fillPaint)
                fillPaint.alpha = 255
                canvas.drawCircle(cx, cy, dot28Px, neonCorePaint)
            }
            CursorSkin.PRECISION_CROSSHAIR -> {
                val arm = radius * 0.92f
                canvas.drawLine(cx - arm, cy, cx - gap35Px, cy, strokePaint)
                canvas.drawLine(cx + gap35Px, cy, cx + arm, cy, strokePaint)
                canvas.drawLine(cx, cy - arm, cx, cy - gap35Px, strokePaint)
                canvas.drawLine(cx, cy + gap35Px, cx, cy + arm, strokePaint)
                canvas.drawCircle(cx, cy, dot20Px, fillPaint)
            }
            CursorSkin.NEON_RING -> {
                val ringRadius = radius * 0.78f
                if (glowEnabled) {
                    neonGlowPaint.strokeWidth = stroke55Px
                    neonGlowPaint.alpha = if (isPinching || isDragging) 85 else 52
                    canvas.drawCircle(cx, cy, ringRadius, neonGlowPaint)

                    neonGlowPaint.strokeWidth = stroke32Px
                    neonGlowPaint.alpha = if (isPinching || isDragging) 145 else 98
                    canvas.drawCircle(cx, cy, ringRadius, neonGlowPaint)
                }

                neonGlowPaint.strokeWidth = stroke18Px
                neonGlowPaint.alpha = 240
                canvas.drawCircle(cx, cy, ringRadius, neonGlowPaint)

                if (glowEnabled) {
                    neonCorePaint.alpha = if (isPinching || isDragging) 120 else 72
                    canvas.drawCircle(cx, cy, dot54Px, neonCorePaint)
                }
                neonCorePaint.alpha = 255
                canvas.drawCircle(cx, cy, dot29Px, neonCorePaint)
            }
            CursorSkin.CLASSIC_ARROW -> {
                // Desktop mouse arrow pointer with exact click hotspot at (cx, cy)
                val s = radius * 1.45f
                cursorPath.reset()
                cursorPath.moveTo(cx, cy)
                cursorPath.lineTo(cx, cy + s * 0.98f)
                cursorPath.lineTo(cx + s * 0.25f, cy + s * 0.74f)
                cursorPath.lineTo(cx + s * 0.44f, cy + s * 1.12f)
                cursorPath.lineTo(cx + s * 0.60f, cy + s * 1.04f)
                cursorPath.lineTo(cx + s * 0.41f, cy + s * 0.66f)
                cursorPath.lineTo(cx + s * 0.74f, cy + s * 0.66f)
                cursorPath.close()

                if (glowEnabled) {
                    neonGlowPaint.strokeWidth = stroke32Px
                    neonGlowPaint.alpha = if (isPinching || isDragging) 130 else 68
                    canvas.drawPath(cursorPath, neonGlowPaint)
                }
                arrowFillPaint.color = if (isDragging) DRAG_EMERALD else accentColor
                canvas.drawPath(cursorPath, arrowFillPaint)
                canvas.drawPath(cursorPath, arrowOutlinePaint)
            }
            CursorSkin.CUSTOM -> {
                val r = radius * 0.92f
                when (customShape) {
                    CustomCursorShape.POINTER -> {
                        val s = radius * 1.38f
                        cursorPath.reset()
                        cursorPath.moveTo(cx, cy)
                        cursorPath.lineTo(cx + s * 0.22f, cy + s * 0.95f)
                        cursorPath.lineTo(cx + s * 0.44f, cy + s * 0.56f)
                        cursorPath.lineTo(cx + s * 0.88f, cy + s * 0.46f)
                        cursorPath.close()
                        if (glowEnabled) {
                            neonGlowPaint.strokeWidth = stroke32Px
                            neonGlowPaint.alpha = 85
                            canvas.drawPath(cursorPath, neonGlowPaint)
                        }
                        canvas.drawPath(cursorPath, fillPaint)
                        canvas.drawPath(cursorPath, arrowOutlinePaint)
                    }
                    CustomCursorShape.DIAMOND -> {
                        cursorPath.reset()
                        cursorPath.moveTo(cx, cy - r)
                        cursorPath.lineTo(cx + r * 0.82f, cy)
                        cursorPath.lineTo(cx, cy + r)
                        cursorPath.lineTo(cx - r * 0.82f, cy)
                        cursorPath.close()
                        if (glowEnabled) {
                            neonGlowPaint.strokeWidth = stroke32Px
                            neonGlowPaint.alpha = 78
                            canvas.drawPath(cursorPath, neonGlowPaint)
                        }
                        canvas.drawPath(cursorPath, fillPaint)
                        canvas.drawPath(cursorPath, whiteRimPaint)
                    }
                    CustomCursorShape.RING_DOT -> {
                        if (glowEnabled) {
                            neonGlowPaint.strokeWidth = stroke32Px
                            neonGlowPaint.alpha = 75
                            canvas.drawCircle(cx, cy, r * 0.85f, neonGlowPaint)
                        }
                        canvas.drawCircle(cx, cy, r * 0.85f, strokePaint)
                        canvas.drawCircle(cx, cy, dot29Px, fillPaint)
                    }
                    CustomCursorShape.CROSS_CIRCLE -> {
                        canvas.drawCircle(cx, cy, r * 0.72f, strokePaint)
                        canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
                        canvas.drawLine(cx, cy - r, cx, cy + r, strokePaint)
                        canvas.drawCircle(cx, cy, dot20Px, fillPaint)
                    }
                    CustomCursorShape.TRIANGLE -> {
                        cursorPath.reset()
                        cursorPath.moveTo(cx, cy - r * 0.95f)
                        cursorPath.lineTo(cx + r * 0.88f, cy + r * 0.75f)
                        cursorPath.lineTo(cx - r * 0.88f, cy + r * 0.75f)
                        cursorPath.close()
                        if (glowEnabled) {
                            neonGlowPaint.strokeWidth = stroke32Px
                            neonGlowPaint.alpha = 78
                            canvas.drawPath(cursorPath, neonGlowPaint)
                        }
                        canvas.drawPath(cursorPath, fillPaint)
                        canvas.drawPath(cursorPath, whiteRimPaint)
                    }
                }
            }
        }

        // Live pinch-progress ring
        if (pinchProgress > 0.02f) {
            val pinchR = radius * 0.88f
            arcRect.set(cx - pinchR, cy - pinchR, cx + pinchR, cy + pinchR)
            canvas.drawArc(arcRect, -90f, 360f * pinchProgress, false, pinchArcPaint)
        }

        // Dwell-click progress arc
        if (dwellProgress > 0.02f) {
            val arcR = radius * 1.04f
            arcRect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
            canvas.drawArc(arcRect, -90f, 360f * dwellProgress, false, dwellArcPaint)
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

    companion object {
        val NEON_PURPLE: Int = Color.parseColor("#8B5CF6")
        val NEON_BLUE: Int = Color.parseColor("#38BDF8")
        val DRAG_EMERALD: Int = Color.parseColor("#10B981")
        val GLASS_FILL_COLOR: Int = Color.parseColor("#990B0B12")
        val GLASS_RIM_COLOR: Int = Color.parseColor("#66FFFFFF")
        val WHITE_RIM_190: Int = Color.argb(190, 255, 255, 255)
    }
}
