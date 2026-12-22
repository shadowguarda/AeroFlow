/*
 * Adapted from qpst4/XGesture (AGPL-3.0)
 * Sources:
 *  - FloatingPointerRadialMenu.kt (sectorIndexAt, iconCenterForSlot, sweepDegrees)
 *  - CornerRadialMenuGeometry.kt (outer-to-inner overlap priority, revealProgress interpolation, hitScale)
 *  - RingAutoSelectTracker.kt (squared-distance origin latch)
 * Upstream commit: 4a9e8e16bc5a7e2bea10947d7c7f4f8b860acf8d
 */
package com.aeroflow.overlay

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure Kotlin 2D point used by [RingLauncherGeometry] and [FloatingPointerBounds]
 * so geometry stays JVM-testable without Compose or Android UI dependencies.
 */
data class Point2D(
    val x: Float,
    val y: Float
)

/**
 * Pure Kotlin polar hit-testing, layout math, and edge clamping for the
 * 8-sector concentric Ring Launcher overlay.
 */
object RingLauncherGeometry {
    const val SLOT_COUNT: Int = 8
    const val HIT_SCALE_NORMAL: Float = 1.35f
    const val HIT_SCALE_EDIT: Float = 1.55f

    /**
     * Angular sweep (in degrees) of each sector in a radial menu.
     */
    fun sweepDegrees(slotCount: Int = SLOT_COUNT): Float {
        val count = slotCount.coerceAtLeast(1)
        return 360f / count
    }

    /**
     * Maps a pointer position to a 0-based sector index clockwise from 12 o'clock (top),
     * or returns `null` if the pointer lies outside `[innerRadius, outerRadius]`.
     */
    fun sectorIndexAt(
        pointerX: Float,
        pointerY: Float,
        centerX: Float,
        centerY: Float,
        innerRadius: Float,
        outerRadius: Float,
        slotCount: Int = SLOT_COUNT
    ): Int? {
        if (slotCount <= 0 || outerRadius <= innerRadius) return null
        val dx = pointerX - centerX
        val dy = pointerY - centerY
        val distance = hypot(dx, dy)
        if (distance < innerRadius || distance > outerRadius) return null

        val sweep = sweepDegrees(slotCount)
        val rawDeg = Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())).toFloat()
        val angle = ((rawDeg % 360f) + 360f) % 360f
        return (((angle + sweep * 0.5f) % 360f) / sweep).toInt().coerceIn(0, slotCount - 1)
    }

    /**
     * Returns the center point of the icon inside [slotIndex] (slot 0 is straight up at 12 o'clock).
     */
    fun iconCenterForSlot(
        slotIndex: Int,
        centerX: Float,
        centerY: Float,
        innerRadius: Float,
        outerRadius: Float,
        slotCount: Int = SLOT_COUNT
    ): Point2D {
        val sweep = sweepDegrees(slotCount)
        val angleRad = (slotIndex * sweep) * (PI / 180.0)
        val ringMid = (innerRadius + outerRadius) * 0.5f
        return Point2D(
            x = centerX + (sin(angleRad) * ringMid).toFloat(),
            y = centerY - (cos(angleRad) * ringMid).toFloat()
        )
    }

    /**
     * Outer-to-inner overlap-priority bubble hit-test adapted from `CornerRadialMenuGeometry.kt`.
     * Interpolates target centers from the anchor using [revealProgress] and applies
     * `hitScale = if (editMode) 1.55f else 1.35f`.
     */
    fun slotIndexAt(
        pointerX: Float,
        pointerY: Float,
        anchorX: Float,
        anchorY: Float,
        targets: List<Point2D>,
        bubbleRadius: Float,
        revealProgress: Float = 1f,
        editMode: Boolean = false,
        slotEnabled: (Int) -> Boolean = { true }
    ): Int? {
        if (targets.isEmpty() || bubbleRadius <= 0f) return null
        val progress = revealProgress.coerceIn(0f, 1f)
        val hitScale = if (editMode) HIT_SCALE_EDIT else HIT_SCALE_NORMAL
        val hitRadius = bubbleRadius * hitScale

        var bestIndex: Int? = null
        var bestDistance = Float.MAX_VALUE
        for (index in targets.lastIndex downTo 0) {
            if (!editMode && !slotEnabled(index)) continue
            val target = targets[index]
            val cx = anchorX + (target.x - anchorX) * progress
            val cy = anchorY + (target.y - anchorY) * progress
            val distance = hypot(pointerX - cx, pointerY - cy)
            if (distance <= hitRadius && distance < bestDistance) {
                bestDistance = distance
                bestIndex = index
            }
        }
        return bestIndex
    }

    /**
     * Euclidean slop distance between the start position and the current pointer position.
     */
    fun inwardSlopDistance(
        startX: Float,
        startY: Float,
        currentX: Float,
        currentY: Float
    ): Float = hypot(currentX - startX, currentY - startY)

    /**
     * Clamps the Ring Launcher anchor center inside screen bounds so the outer ring never clips.
     */
    fun clampAnchor(
        rawX: Float,
        rawY: Float,
        screenWidth: Float,
        screenHeight: Float,
        outerRadius: Float,
        marginPx: Float = 0f
    ): Point2D {
        val pad = outerRadius + marginPx
        val minX = pad
        val maxX = (screenWidth - pad).coerceAtLeast(minX)
        val minY = pad
        val maxY = (screenHeight - pad).coerceAtLeast(minY)
        val cx = if (screenWidth <= pad * 2f) screenWidth * 0.5f else rawX.coerceIn(minX, maxX)
        val cy = if (screenHeight <= pad * 2f) screenHeight * 0.5f else rawY.coerceIn(minY, maxY)
        return Point2D(cx, cy)
    }
}

/**
 * One-way latch tracking whether the pointer moved away from its summon origin by more than [slopPx].
 * Uses squared distance to avoid `sqrt`, and latches against the raw summon origin (not the clamped
 * ring anchor) so edge clamping never eats the slop tolerance.
 *
 * Adapted from `RingAutoSelectTracker.kt` (`qpst4/XGesture`, AGPL-3.0).
 */
class RingAutoSelectTracker(
    originX: Float = 0f,
    originY: Float = 0f,
    slopPx: Float = 16f
) {
    private var originX: Float = originX
    private var originY: Float = originY
    private var slopSq: Float = slopPx.coerceAtLeast(0f).let { it * it }

    var moved: Boolean = false
        private set

    fun reset(originX: Float, originY: Float, slopPx: Float? = null) {
        this.originX = originX
        this.originY = originY
        if (slopPx != null) {
            this.slopSq = slopPx.coerceAtLeast(0f).let { it * it }
        }
        moved = false
    }

    /**
     * Updates tracking with the current pointer position and returns `true` if movement
     * has exceeded the slop threshold during this session.
     */
    fun update(currentX: Float, currentY: Float): Boolean {
        if (moved) return true
        val dx = currentX - originX
        val dy = currentY - originY
        if (dx * dx + dy * dy > slopSq) {
            moved = true
        }
        return moved
    }
}
