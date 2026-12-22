package com.aeroflow.core.cursor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.aeroflow.core.model.CursorStyle

/**
 * Draws every cursor style. Shared by the overlay and the settings preview so both look identical.
 * (x, y) is the click hotspot: the tip for pointer styles, the center for dot/ring/crosshair.
 * No blur filters, for budget GPUs.
 */
class CursorPainter(private val density: Float) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val rect = RectF()

    fun draw(
        canvas: Canvas,
        x: Float,
        y: Float,
        sizeDp: Float,
        color: Int,
        style: CursorStyle,
        glow: Boolean,
        pressed: Boolean = false,
        pulse: Float = 0f,
        dwell: Float = 0f,
        custom: Bitmap? = null
    ) {
        val size = sizeDp * density * if (pressed) 0.88f else 1f
        val r = size * 0.5f

        if (pulse > 0f && pulse < 1f) {
            line(color, 1.8f, ((1f - pulse) * 210f).toInt())
            canvas.drawCircle(x, y, r * (1f + pulse * 1.15f), stroke)
        }

        when (style) {
            CursorStyle.ARROW -> {
                arrowPath(x, y, size)
                if (glow) glowPath(canvas, color)
                fill(color)
                canvas.drawPath(path, fill)
                line(Color.BLACK, 1.4f, 230)
                canvas.drawPath(path, stroke)
            }
            CursorStyle.CUSTOM -> {
                if (custom != null) {
                    val longest = maxOf(custom.width, custom.height).coerceAtLeast(1)
                    val scale = size * 1.3f / longest
                    rect.set(x, y, x + custom.width * scale, y + custom.height * scale)
                    if (glow) {
                        fill(color, 60)
                        canvas.drawCircle(rect.centerX(), rect.centerY(), size * 0.75f, fill)
                    }
                    canvas.drawBitmap(custom, null, rect, bitmapPaint)
                } else {
                    draw(canvas, x, y, sizeDp, color, CursorStyle.ARROW, glow, pressed)
                }
            }
            CursorStyle.GLASS -> {
                arrowPath(x, y, size * 1.08f)
                if (glow) glowPath(canvas, color)
                fill.color = Color.WHITE
                fill.shader = LinearGradient(
                    x, y, x + size * 0.6f, y + size,
                    withAlpha(Color.WHITE, 190), withAlpha(color, 90), Shader.TileMode.CLAMP
                )
                canvas.drawPath(path, fill)
                fill.shader = null
                line(Color.WHITE, 1.3f, 235)
                canvas.drawPath(path, stroke)
            }
            CursorStyle.COMET -> {
                path.reset()
                path.moveTo(x, y)
                path.quadTo(x + size * 0.75f, y + size * 0.12f, x + size * 0.82f, y + size * 0.55f)
                path.cubicTo(
                    x + size * 0.86f, y + size * 0.95f,
                    x + size * 0.28f, y + size * 1.02f,
                    x + size * 0.2f, y + size * 0.62f
                )
                path.close()
                if (glow) glowPath(canvas, color)
                fill.color = Color.WHITE
                fill.shader = LinearGradient(
                    x, y, x + size * 0.7f, y + size * 0.8f,
                    Color.WHITE, color, Shader.TileMode.CLAMP
                )
                canvas.drawPath(path, fill)
                fill.shader = null
                fill(Color.WHITE)
                canvas.drawCircle(x + size * 0.52f, y + size * 0.58f, size * 0.09f, fill)
            }
            CursorStyle.DOT -> {
                if (glow) {
                    fill(color, 70)
                    canvas.drawCircle(x, y, r * 0.75f, fill)
                }
                fill(color)
                canvas.drawCircle(x, y, r * 0.42f, fill)
                line(Color.WHITE, 1.5f, 190)
                canvas.drawCircle(x, y, r * 0.42f, stroke)
            }
            CursorStyle.CROSSHAIR -> {
                val arm = r * 0.95f
                val gap = 3.5f * density
                if (glow) {
                    line(color, 5.5f, 60)
                    cross(canvas, x, y, arm, gap)
                }
                line(color, 1.8f, 255)
                cross(canvas, x, y, arm, gap)
                fill(color)
                canvas.drawCircle(x, y, 1.6f * density, fill)
            }
            CursorStyle.RING, CursorStyle.NEON -> {
                val neon = style == CursorStyle.NEON
                val ring = r * 0.75f
                if (glow) {
                    line(color, if (neon) 6f else 4f, 60)
                    canvas.drawCircle(x, y, ring, stroke)
                }
                fill(color, if (pressed) 140 else 55)
                canvas.drawCircle(x, y, ring, fill)
                line(if (neon) NEON_PURPLE else color, 2f, 255)
                canvas.drawCircle(x, y, ring, stroke)
                fill(color)
                canvas.drawCircle(x, y, 2.8f * density, fill)
            }
        }

        if (dwell > 0.02f) {
            line(Color.WHITE, 2f, 255)
            rect.set(x - r, y - r, x + r, y + r)
            canvas.drawArc(rect, -90f, 360f * dwell.coerceAtMost(1f), false, stroke)
        }
    }

    /** One fading trail dot; [strength] runs from 0 (oldest) to 1 (newest). */
    fun drawTrailDot(canvas: Canvas, x: Float, y: Float, sizeDp: Float, color: Int, strength: Float) {
        val s = strength.coerceIn(0f, 1f)
        fill(color, (s * 130f).toInt())
        canvas.drawCircle(x, y, sizeDp * density * (0.06f + 0.14f * s), fill)
    }

    private fun arrowPath(x: Float, y: Float, size: Float) {
        val u = size / 20f
        path.reset()
        path.moveTo(x, y)
        path.lineTo(x, y + 18f * u)
        path.lineTo(x + 4.4f * u, y + 14f * u)
        path.lineTo(x + 7.4f * u, y + 21f * u)
        path.lineTo(x + 10.6f * u, y + 19.6f * u)
        path.lineTo(x + 7.6f * u, y + 12.8f * u)
        path.lineTo(x + 13f * u, y + 12.8f * u)
        path.close()
    }

    private fun glowPath(canvas: Canvas, color: Int) {
        line(color, 6f, 55)
        canvas.drawPath(path, stroke)
        line(color, 3.5f, 90)
        canvas.drawPath(path, stroke)
    }

    private fun cross(canvas: Canvas, x: Float, y: Float, arm: Float, gap: Float) {
        canvas.drawLine(x - arm, y, x - gap, y, stroke)
        canvas.drawLine(x + gap, y, x + arm, y, stroke)
        canvas.drawLine(x, y - arm, x, y - gap, stroke)
        canvas.drawLine(x, y + gap, x, y + arm, stroke)
    }

    private fun fill(color: Int, alpha: Int = 255) {
        fill.shader = null
        fill.color = withAlpha(color, alpha)
    }

    private fun line(color: Int, widthDp: Float, alpha: Int) {
        stroke.color = withAlpha(color, alpha)
        stroke.strokeWidth = widthDp * density
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private companion object {
        val NEON_PURPLE: Int = Color.parseColor("#8B5CF6")
    }
}
