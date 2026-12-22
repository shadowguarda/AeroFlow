/*
 * Adapted from qpst4/XGesture (AGPL-3.0)
 * Sources:
 *  - RingLauncherRenderer.kt (2-pass draw order, SELECTION_SCALE = 1.18f, dwell countdown ring, preview label flip/ellipsize)
 *  - FloatingPointerRadialMenu.kt (addRingSector path geometry, 8-sector radial dividers)
 * Upstream commit: 4a9e8e16bc5a7e2bea10947d7c7f4f8b860acf8d
 *
 * Note: All Paint, RectF, Path, and TextPaint instances are hoisted to fields so onDraw() performs ZERO allocations.
 */
package com.aeroflow.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.RingSliceAction
import com.aeroflow.core.model.defaultRingSlices
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen non-focusable overlay View rendering AeroFlow's 8-sector concentric Ring Launcher.
 *
 * Styled with AMOLED Liquid Glass tokens:
 * - Fill: `#E60B0B12`
 * - Subtle rim: `#38FFFFFF`
 * - Active highlight: `#8B5CF6` & `#38BDF8`
 */
class RingLauncherOverlayView(context: Context) : View(context) {

    private val density: Float = resources.displayMetrics.density
    private val slotCount: Int = RingLauncherGeometry.SLOT_COUNT

    private var slices: List<RingSliceAction> = defaultRingSlices()
    private var anchorX: Float = 0f
    private var anchorY: Float = 0f
    private var innerRadiusPx: Float = dpToPx(44f)
    private var outerRadiusPx: Float = dpToPx(124f)
    private var revealProgress: Float = 1f
    private var highlightedSliceIndex: Int = -1
    private var dwellProgress: Float = 0f
    private var flipPreviewToBottom: Boolean = false

    // Pre-cached short glyph labels to avoid String allocations in onDraw
    private val sliceGlyphs: Array<String> = Array(slotCount) { "" }
    private val sliceLabels: Array<String> = Array(slotCount) { "" }
    private var cachedPreviewSliceIndex: Int = -1
    private var cachedPreviewWidthPx: Float = -1f
    private var cachedPreviewText: String = ""

    // --- Hoisted drawing objects (ZERO allocations in onDraw) ---
    private val sectorPath = Path()
    private val outerRect = RectF()
    private val innerRect = RectF()
    private val dwellArcRect = RectF()
    private val previewPillRect = RectF()

    private val ringBaseFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = GLASS_FILL_COLOR
    }
    private val ringSliceHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = HIGHLIGHT_FILL_COLOR
    }
    private val ringRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = SUBTLE_RIM_COLOR
        strokeWidth = dpToPx(1.2f)
    }
    private val ringHighlightRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ACCENT_BLUE_COLOR
        strokeWidth = dpToPx(2.0f)
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = DIVIDER_COLOR
        strokeWidth = dpToPx(1.0f)
    }
    private val centerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = CENTER_FILL_COLOR
    }
    private val centerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ACCENT_PURPLE_COLOR
        strokeWidth = dpToPx(1.6f)
    }
    private val emptyDashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = EMPTY_DASH_COLOR
        strokeWidth = dpToPx(1.2f)
        pathEffect = DashPathEffect(floatArrayOf(dpToPx(3.5f), dpToPx(2.5f)), 0f)
    }
    private val dwellBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(60, 255, 255, 255)
        strokeWidth = dpToPx(3.0f)
    }
    private val dwellArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = ACCENT_BLUE_COLOR
        strokeWidth = dpToPx(3.0f)
    }
    private val iconTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = spToPx(13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val labelTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 230, 230, 235)
        textAlign = Paint.Align.CENTER
        textSize = spToPx(9f)
        typeface = Typeface.DEFAULT
    }
    private val previewBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = GLASS_FILL_COLOR
    }
    private val previewBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ACCENT_PURPLE_COLOR
        strokeWidth = dpToPx(1.2f)
    }
    private val previewTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = spToPx(13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    init {
        isClickable = false
        isFocusable = false
        rebuildSliceCache()
    }

    fun getOuterRadiusPx(): Float = outerRadiusPx
    fun getInnerRadiusPx(): Float = innerRadiusPx

    fun setSlices(newSlices: List<RingSliceAction>) {
        slices = if (newSlices.isEmpty()) defaultRingSlices() else newSlices.take(slotCount)
        rebuildSliceCache()
        invalidate()
    }

    fun setAnchor(x: Float, y: Float) {
        anchorX = x
        anchorY = y
        val topThreshold = height.takeIf { it > 0 }?.let { it * 0.28f } ?: dpToPx(200f)
        flipPreviewToBottom = y < topThreshold
        invalidate()
    }

    fun setRevealProgress(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        if (revealProgress != clamped) {
            revealProgress = clamped
            invalidate()
        }
    }

    fun setHighlightedSlice(index: Int) {
        if (highlightedSliceIndex != index) {
            highlightedSliceIndex = index
            cachedPreviewSliceIndex = -1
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

    fun getAnchor(): Point2D = Point2D(anchorX, anchorY)

    fun getSliceAt(index: Int): RingSliceAction? {
        return slices.firstOrNull { it.index == index } ?: slices.getOrNull(index)
    }

    private fun rebuildSliceCache() {
        for (i in 0 until slotCount) {
            val slice = slices.firstOrNull { it.index == i } ?: slices.getOrNull(i)
            sliceGlyphs[i] = glyphFor(slice)
            sliceLabels[i] = slice?.label?.take(10) ?: ""
        }
        cachedPreviewSliceIndex = -1
    }

    private fun glyphFor(slice: RingSliceAction?): String {
        if (slice == null || slice.actionType == ActionType.NONE) return "+"
        return when (slice.iconKey) {
            "home" -> "⌂"
            "back" -> "‹"
            "quick_tools" -> "⊞"
            "play_pause" -> "⏯"
            "screenshot" -> "◎"
            "notifications" -> "◫"
            "seek_forward" -> "»"
            "seek_backward" -> "«"
            "recents" -> "▢"
            else -> slice.label.firstOrNull()?.uppercase() ?: "•"
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val progress = revealProgress
        if (progress <= 0.01f) return

        val cx = anchorX
        val cy = anchorY
        val curInner = innerRadiusPx * (0.4f + 0.6f * progress)
        val curOuter = outerRadiusPx * (0.4f + 0.6f * progress)
        val sweep = RingLauncherGeometry.sweepDegrees(slotCount)

        // Two-pass draw so the highlighted slice always renders cleanly on top at SELECTION_SCALE
        for (pass in 0..1) {
            for (slot in 0 until slotCount) {
                val isHighlighted = slot == highlightedSliceIndex
                if ((pass == 0 && isHighlighted) || (pass == 1 && !isHighlighted)) continue

                val sliceScale = if (isHighlighted) SELECTION_SCALE else 1.0f
                val sInner = curInner
                val sOuter = curOuter * sliceScale

                outerRect.set(cx - sOuter, cy - sOuter, cx + sOuter, cy + sOuter)
                innerRect.set(cx - sInner, cy - sInner, cx + sInner, cy + sInner)
                addRingSector(sectorPath, outerRect, innerRect, slot, sweep)

                val slice = slices.firstOrNull { it.index == slot } ?: slices.getOrNull(slot)
                val isEmpty = slice == null || slice.actionType == ActionType.NONE

                if (isHighlighted) {
                    canvas.drawPath(sectorPath, ringSliceHighlightPaint)
                    canvas.drawPath(sectorPath, ringHighlightRimPaint)
                } else {
                    canvas.drawPath(sectorPath, ringBaseFillPaint)
                    canvas.drawPath(sectorPath, if (isEmpty) emptyDashPaint else ringRimPaint)
                }

                // Icon glyph & short label centered inside slice
                val angleRad = (slot * sweep) * (PI / 180.0)
                val midR = (sInner + sOuter) * 0.5f
                val ix = cx + (sin(angleRad) * midR).toFloat()
                val iy = cy - (cos(angleRad) * midR).toFloat()

                iconTextPaint.alpha = (255 * progress).toInt().coerceIn(0, 255)
                iconTextPaint.color = if (isHighlighted) ACCENT_BLUE_COLOR else Color.WHITE
                canvas.drawText(sliceGlyphs[slot], ix, iy + dpToPx(2f), iconTextPaint)

                labelTextPaint.alpha = (210 * progress).toInt().coerceIn(0, 255)
                canvas.drawText(sliceLabels[slot], ix, iy + dpToPx(15f), labelTextPaint)
            }
        }

        // Radial divider lines between sectors
        dividerPaint.alpha = (180 * progress).toInt().coerceIn(0, 255)
        for (slot in 0 until slotCount) {
            val edgeDeg = -90f - sweep * 0.5f + slot * sweep
            val edgeRad = edgeDeg * (PI / 180.0)
            val cosA = cos(edgeRad).toFloat()
            val sinA = sin(edgeRad).toFloat()
            canvas.drawLine(
                cx + cosA * curInner,
                cy + sinA * curInner,
                cx + cosA * curOuter,
                cy + sinA * curOuter,
                dividerPaint
            )
        }

        // Inner center hub circle
        canvas.drawCircle(cx, cy, curInner - dpToPx(2f), centerFillPaint)
        canvas.drawCircle(cx, cy, curInner - dpToPx(2f), centerRimPaint)

        // Dwell countdown ring around the center hub
        if (dwellProgress > 0.01f) {
            val arcR = curInner + dpToPx(2.5f)
            dwellArcRect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
            canvas.drawCircle(cx, cy, arcR, dwellBgPaint)
            canvas.drawArc(dwellArcRect, -90f, 360f * dwellProgress, false, dwellArcPaint)
        }

        // Selection preview pill (flips bottom/top depending on anchor Y)
        if (highlightedSliceIndex in 0 until slotCount) {
            drawSelectionPreview(canvas, cx, cy, curOuter, highlightedSliceIndex)
        }
    }

    private fun drawSelectionPreview(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        curOuter: Float,
        slotIndex: Int
    ) {
        val slice = slices.firstOrNull { it.index == slotIndex } ?: slices.getOrNull(slotIndex)
        val rawLabel = slice?.label ?: return
        val maxTextWidth = (width.takeIf { it > 0 }?.times(0.70f) ?: dpToPx(240f))
        if (cachedPreviewSliceIndex != slotIndex || cachedPreviewWidthPx != maxTextWidth) {
            cachedPreviewSliceIndex = slotIndex
            cachedPreviewWidthPx = maxTextWidth
            cachedPreviewText = TextUtils.ellipsize(
                rawLabel,
                previewTextPaint,
                maxTextWidth,
                TextUtils.TruncateAt.END
            ).toString()
        }

        val textW = previewTextPaint.measureText(cachedPreviewText)
        val pillW = textW + dpToPx(28f)
        val pillH = dpToPx(34f)
        val halfW = pillW * 0.5f

        val minCx = halfW + dpToPx(12f)
        val maxCx = (width - halfW - dpToPx(12f)).coerceAtLeast(minCx)
        val pillCx = cx.coerceIn(minCx, maxCx)

        val offset = curOuter * SELECTION_SCALE + dpToPx(22f)
        val pillCy = if (flipPreviewToBottom) {
            (cy + offset).coerceAtMost((height - pillH).coerceAtLeast(pillH))
        } else {
            (cy - offset).coerceAtLeast(dpToPx(64f))
        }

        previewPillRect.set(pillCx - halfW, pillCy - pillH * 0.5f, pillCx + halfW, pillCy + pillH * 0.5f)
        val corner = pillH * 0.5f
        canvas.drawRoundRect(previewPillRect, corner, corner, previewBgPaint)
        canvas.drawRoundRect(previewPillRect, corner, corner, previewBorderPaint)

        val textBaseline = pillCy - (previewTextPaint.descent() + previewTextPaint.ascent()) * 0.5f
        canvas.drawText(cachedPreviewText, pillCx, textBaseline, previewTextPaint)
    }

    /**
     * Builds a single ring sector path into the pre-allocated [outPath].
     */
    private fun addRingSector(
        outPath: Path,
        outer: RectF,
        inner: RectF,
        slot: Int,
        sweepDeg: Float
    ) {
        outPath.reset()
        val startAngle = -90f - sweepDeg * 0.5f + slot * sweepDeg
        outPath.arcTo(outer, startAngle, sweepDeg, true)
        outPath.arcTo(inner, startAngle + sweepDeg, -sweepDeg, false)
        outPath.close()
    }

    private fun dpToPx(dp: Float): Float = dp * density

    private fun spToPx(sp: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        sp,
        resources.displayMetrics
    )

    companion object {
        const val SELECTION_SCALE: Float = 1.18f
        val GLASS_FILL_COLOR: Int = Color.parseColor("#E60B0B12")
        val CENTER_FILL_COLOR: Int = Color.parseColor("#F008090F")
        val SUBTLE_RIM_COLOR: Int = Color.parseColor("#38FFFFFF")
        val DIVIDER_COLOR: Int = Color.parseColor("#24FFFFFF")
        val EMPTY_DASH_COLOR: Int = Color.parseColor("#44FFFFFF")
        val HIGHLIGHT_FILL_COLOR: Int = Color.argb(115, 139, 92, 246)
        val ACCENT_PURPLE_COLOR: Int = Color.parseColor("#8B5CF6")
        val ACCENT_BLUE_COLOR: Int = Color.parseColor("#38BDF8")
    }
}
