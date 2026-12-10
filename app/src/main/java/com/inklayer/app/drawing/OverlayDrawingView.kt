package com.inklayer.app.drawing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.inklayer.app.core.DrawingTool
import com.inklayer.app.core.InkPoint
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

    // ---- finished ink is cached in one bitmap; only the live stroke is drawn every frame ----
    private var inkCache: Bitmap? = null
    private var inkCanvas: Canvas? = null
    private var cachedRevision = -1
    private var cachedCount = 0
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    // ---- temporary (fading) ink: kept apart from the engine, so it is never saved or undone ----
    private val tempStrokes = mutableListOf<InkStroke>()
    private var tempPoints: MutableList<InkPoint>? = null
    private var tempDrawing = false
    private var tempLastActivity = 0L

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        inkCache?.recycle()
        inkCache = null
        inkCanvas = null
        if (w > 0 && h > 0) {
            inkCache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { inkCanvas = Canvas(it) }
        }
        cachedRevision = -1
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val toolType = event.getToolType(0)
        val isStylus = toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER
        if (!isStylus && !acceptFingerInput) return false

        // Eraser end of the pen, or holding the S Pen side button, erases temporarily.
        val sideButtonHeld = event.buttonState and
            (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_SECONDARY) != 0
        val effectiveTool = if (toolType == MotionEvent.TOOL_TYPE_ERASER || sideButtonHeld) DrawingTool.ERASER else currentTool

        if (effectiveTool == DrawingTool.TEMPORARY) return handleTemporary(event, isStylus)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                engine.beginStroke(
                    event.x, event.y, event.pressure, event.getAxisValue(MotionEvent.AXIS_TILT),
                    currentColor, currentWidth, effectiveTool, pressureSensitive = isStylus
                )
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.historySize) {
                    engine.extendStroke(
                        event.getHistoricalX(i), event.getHistoricalY(i),
                        event.getHistoricalPressure(i), 0f
                    )
                }
                engine.extendStroke(event.x, event.y, event.pressure, event.getAxisValue(MotionEvent.AXIS_TILT))
            }
            MotionEvent.ACTION_UP -> {
                val finished = engine.endStroke()
                invalidate()
                finished?.let { onStrokeFinished?.invoke(it) }
                onChanged?.invoke()
                return true
            }
            MotionEvent.ACTION_CANCEL -> engine.cancelStroke()
            else -> return false
        }
        invalidate()
        return true
    }

    private fun handleTemporary(event: MotionEvent, pressure: Boolean): Boolean {
        tempLastActivity = SystemClock.uptimeMillis()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tempDrawing = true
                val points = mutableListOf(InkPoint(event.x, event.y, event.pressure))
                tempPoints = points
                tempStrokes += InkStroke(
                    points = points, color = currentColor, width = currentWidth,
                    tool = DrawingTool.TEMPORARY, pressureSensitive = pressure
                )
            }
            MotionEvent.ACTION_MOVE -> {
                val points = tempPoints ?: return true
                for (i in 0 until event.historySize) {
                    points += InkPoint(event.getHistoricalX(i), event.getHistoricalY(i), event.getHistoricalPressure(i))
                }
                points += InkPoint(event.x, event.y, event.pressure)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                tempDrawing = false
                tempPoints = null
            }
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
        for (stroke in tempStrokes) {
            val paint = StrokeRenderer.paintFor(DrawingTool.PEN, stroke.color, stroke.width).apply {
                setShadowLayer(stroke.width * 1.5f, 0f, 0f, stroke.color.toInt())
                this.alpha = (255 * alpha).toInt()
            }
            StrokeRenderer.drawStroke(canvas, stroke, paint)
        }
        postInvalidateOnAnimation()
    }

    /** Brings the bitmap cache up to date: appends new strokes, or redraws all after undo/erase. */
    private fun refreshCache() {
        val cache = inkCache ?: return
        val c = inkCanvas ?: return
        val strokes = engine.currentStrokes()
        if (engine.revision == cachedRevision) return
        val appendOnly = cachedRevision >= 0 && strokes.size == cachedCount + 1 && engine.revision == cachedRevision + 1
        if (appendOnly) {
            StrokeRenderer.drawStroke(c, strokes.last())
        } else {
            cache.eraseColor(Color.TRANSPARENT)
            StrokeRenderer.draw(c, strokes)
        }
        cachedRevision = engine.revision
        cachedCount = strokes.size
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        refreshCache()
        val cache = inkCache
        if (cache != null) canvas.drawBitmap(cache, 0f, 0f, bitmapPaint)
        else StrokeRenderer.draw(canvas, engine.currentStrokes())
        engine.activeStroke()?.let { StrokeRenderer.drawStroke(canvas, it) }
        drawTemporary(canvas)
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
