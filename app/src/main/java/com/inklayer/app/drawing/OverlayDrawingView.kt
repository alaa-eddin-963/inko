package com.inklayer.app.drawing

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.util.AttributeSet
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.inklayer.app.core.DrawingTool
import com.inklayer.app.core.InkStroke

/**
 * Transparent canvas that renders ink strokes and turns stylus MotionEvents into strokes via
 * [DrawingEngine]. Finger input is ignored by default so the S Pen remains the drawing tool and
 * accidental palm/finger touches don't leave marks (Android's own palm-rejection on genuine touch
 * events is left to the hardware driver; this view only adds a software layer on top of it).
 */
class OverlayDrawingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    val engine = DrawingEngine()

    var currentTool: DrawingTool = DrawingTool.PEN
    var currentColor: Long = 0xFF7C6CFF
    var currentWidth: Float = 6f
    var acceptFingerInput: Boolean = false
    var onStrokeFinished: ((InkStroke) -> Unit)? = null
    /** Called whenever the stroke list changes (stroke added/erased, undo, redo, clear, load). */
    var onChanged: (() -> Unit)? = null

    private val renderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        isDither = true
    }

    private var livePath: Path? = null
    private var livePaint: Paint? = null

    // ---- temporary (fading) ink: kept apart from the engine, so it is never saved or undone ----
    private val tempStrokes = mutableListOf<Pair<Path, Paint>>()
    private var tempDrawing = false
    private var tempLastActivity = 0L

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val toolType = event.getToolType(0)
        val isStylus = toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER
        if (!isStylus && !acceptFingerInput) return false

        // Eraser end of the pen, or holding the S Pen side button, erases temporarily.
        val sideButtonHeld = event.buttonState and
            (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_SECONDARY) != 0
        val effectiveTool = if (toolType == MotionEvent.TOOL_TYPE_ERASER || sideButtonHeld) DrawingTool.ERASER else currentTool

        if (effectiveTool == DrawingTool.TEMPORARY) return handleTemporary(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                engine.beginStroke(
                    event.x, event.y, event.pressure, event.getAxisValue(MotionEvent.AXIS_TILT),
                    currentColor, currentWidth, effectiveTool
                )
                livePath = Path().apply { moveTo(event.x, event.y) }
                livePaint = paintFor(effectiveTool, currentColor, currentWidth)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.historySize) {
                    engine.extendStroke(
                        event.getHistoricalX(i), event.getHistoricalY(i),
                        event.getHistoricalPressure(i), 0f
                    )
                }
                engine.extendStroke(event.x, event.y, event.pressure, event.getAxisValue(MotionEvent.AXIS_TILT))
                livePath?.lineTo(event.x, event.y)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val finished = engine.endStroke()
                livePath = null
                livePaint = null
                invalidate()
                finished?.let { onStrokeFinished?.invoke(it) }
                onChanged?.invoke()
            }
            MotionEvent.ACTION_CANCEL -> {
                engine.cancelStroke()
                livePath = null
                livePaint = null
                invalidate()
            }
            else -> return false
        }
        return true
    }

    private fun handleTemporary(event: MotionEvent): Boolean {
        tempLastActivity = SystemClock.uptimeMillis()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tempDrawing = true
                val paint = paintFor(DrawingTool.PEN, currentColor, currentWidth).apply {
                    setShadowLayer(currentWidth * 1.5f, 0f, 0f, currentColor.toInt())
                }
                tempStrokes += Path().apply { moveTo(event.x, event.y) } to paint
            }
            MotionEvent.ACTION_MOVE -> {
                val path = tempStrokes.lastOrNull()?.first ?: return true
                for (i in 0 until event.historySize) path.lineTo(event.getHistoricalX(i), event.getHistoricalY(i))
                path.lineTo(event.x, event.y)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> tempDrawing = false
            else -> return false
        }
        postInvalidateOnAnimation()
        return true
    }

    /** Draws the temporary ink; all of it fades out together once the pen has rested a moment. */
    private fun drawTemporary(canvas: Canvas) {
        if (tempStrokes.isEmpty()) return
        val idle = SystemClock.uptimeMillis() - tempLastActivity
        val alpha = when {
            tempDrawing || idle <= TEMP_HOLD_MS -> 1f
            else -> 1f - (idle - TEMP_HOLD_MS).toFloat() / TEMP_FADE_MS
        }
        if (alpha <= 0f) {
            tempStrokes.clear()
            return
        }
        for ((path, paint) in tempStrokes) {
            paint.alpha = (255 * alpha).toInt()
            canvas.drawPath(path, paint)
        }
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        StrokeRenderer.draw(canvas, engine.currentStrokes())
        drawTemporary(canvas)
        val path = livePath
        val paint = livePaint
        if (path != null && paint != null) {
            canvas.drawPath(path, paint)
        }
    }

    private fun paintFor(tool: DrawingTool, color: Long, width: Float): Paint {
        return Paint(renderPaint).apply {
            when (tool) {
                DrawingTool.PEN, DrawingTool.TEMPORARY -> {
                    this.color = color.toInt()
                    this.strokeWidth = width
                    this.alpha = 255
                    xfermode = null
                }
                DrawingTool.HIGHLIGHTER -> {
                    this.color = color.toInt()
                    this.strokeWidth = width * 4
                    this.alpha = 110
                    xfermode = null
                }
                DrawingTool.ERASER -> {
                    this.color = Color.TRANSPARENT
                    this.strokeWidth = width * 3
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
            }
        }
    }

    fun undo() {
        if (engine.undo()) invalidate()
        onChanged?.invoke()
    }

    fun redo() {
        if (engine.redo()) invalidate()
        onChanged?.invoke()
    }

    fun clearAll() {
        engine.clear()
        invalidate()
        onChanged?.invoke()
    }

    companion object {
        private const val TEMP_HOLD_MS = 1500L
        private const val TEMP_FADE_MS = 600L
    }

    fun loadStrokes(strokes: List<InkStroke>) {
        engine.loadStrokes(strokes)
        invalidate()
    }
}
