package com.inklayer.app.drawing

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.inklayer.app.core.DrawingTool
import com.inklayer.app.core.InkStroke

/** Shared stroke-to-canvas rendering used by the live overlay view and by flattening at save time. */
object StrokeRenderer {

    fun draw(canvas: Canvas, strokes: List<InkStroke>) {
        for (stroke in strokes) {
            val paint = paintFor(stroke.tool, stroke.color, stroke.width)
            val pts = stroke.points
            if (pts.isEmpty()) continue
            val path = Path().apply { moveTo(pts[0].x, pts[0].y) }
            for (i in 1 until pts.size) path.lineTo(pts[i].x, pts[i].y)
            canvas.drawPath(path, paint)
        }
    }

    private fun paintFor(tool: DrawingTool, color: Long, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            when (tool) {
                DrawingTool.PEN, DrawingTool.TEMPORARY -> { this.color = color.toInt(); strokeWidth = width; alpha = 255 }
                DrawingTool.HIGHLIGHTER -> { this.color = color.toInt(); strokeWidth = width * 4; alpha = 110 }
                DrawingTool.ERASER -> {
                    this.color = Color.TRANSPARENT
                    strokeWidth = width * 3
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
            }
        }
}
