package com.inklayer.app.drawing

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.inklayer.app.core.DrawingTool
import com.inklayer.app.core.InkPoint
import com.inklayer.app.core.InkStroke

/**
 * Shared stroke-to-canvas rendering used by the live overlay view and by flattening at save time.
 *
 * Strokes are smoothed with quadratic curves through the midpoints of the sampled points. Pen
 * strokes made with a pressure-sensitive stylus are drawn segment by segment, each segment's width
 * following the pen pressure, so handwriting gets natural thick and thin parts.
 */
object StrokeRenderer {

    private val scratchPath = Path()

    fun draw(canvas: Canvas, strokes: List<InkStroke>) {
        for (stroke in strokes) drawStroke(canvas, stroke)
    }

    fun drawStroke(canvas: Canvas, stroke: InkStroke, paint: Paint = paintFor(stroke.tool, stroke.color, stroke.width)) {
        val pts = stroke.points
        if (pts.isEmpty()) return
        val variable = stroke.pressureSensitive &&
            (stroke.tool == DrawingTool.PEN || stroke.tool == DrawingTool.TEMPORARY) && pts.size > 2
        if (variable) drawVariableWidth(canvas, pts, paint, stroke.width)
        else canvas.drawPath(smoothPath(pts, scratchPath), paint)
    }

    /** A single smooth path (used where width is constant, and for highlighter overlap-free alpha). */
    fun smoothPath(pts: List<InkPoint>, out: Path = Path()): Path {
        out.reset()
        out.moveTo(pts[0].x, pts[0].y)
        if (pts.size < 3) {
            out.lineTo(pts.last().x, pts.last().y)
            return out
        }
        for (i in 1 until pts.size - 1) {
            val p = pts[i]
            val n = pts[i + 1]
            out.quadTo(p.x, p.y, (p.x + n.x) / 2f, (p.y + n.y) / 2f)
        }
        out.lineTo(pts.last().x, pts.last().y)
        return out
    }

    /** Each curve segment gets its own width from the (smoothed) pressure at its control point. */
    private fun drawVariableWidth(canvas: Canvas, pts: List<InkPoint>, paint: Paint, baseWidth: Float) {
        var startX = pts[0].x
        var startY = pts[0].y
        var prevPressure = pts[0].pressure
        for (i in 1 until pts.size) {
            val p = pts[i]
            val endX: Float
            val endY: Float
            if (i < pts.size - 1) {
                val n = pts[i + 1]
                endX = (p.x + n.x) / 2f
                endY = (p.y + n.y) / 2f
            } else {
                endX = p.x
                endY = p.y
            }
            // Light smoothing so pressure noise does not make the line wobble in thickness.
            val pressure = prevPressure * 0.6f + p.pressure * 0.4f
            prevPressure = pressure
            paint.strokeWidth = baseWidth * pressureFactor(pressure)
            scratchPath.reset()
            scratchPath.moveTo(startX, startY)
            scratchPath.quadTo(p.x, p.y, endX, endY)
            canvas.drawPath(scratchPath, paint)
            startX = endX
            startY = endY
        }
    }

    /** Maps S Pen pressure (0..1) to a width multiplier: light touch ~0.45x, normal ~1x, hard ~1.6x. */
    private fun pressureFactor(pressure: Float): Float = (0.35f + 1.25f * pressure).coerceIn(0.35f, 1.6f)

    fun paintFor(tool: DrawingTool, color: Long, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            isDither = true
            when (tool) {
                DrawingTool.PEN, DrawingTool.TEMPORARY, DrawingTool.LASSO, DrawingTool.TEXT_SELECT -> { this.color = color.toInt(); strokeWidth = width; alpha = 255 }
                DrawingTool.HIGHLIGHTER -> { this.color = color.toInt(); strokeWidth = width * 4; alpha = 110 }
                DrawingTool.ERASER -> {
                    this.color = Color.TRANSPARENT
                    strokeWidth = width * 3
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
            }
        }
}
