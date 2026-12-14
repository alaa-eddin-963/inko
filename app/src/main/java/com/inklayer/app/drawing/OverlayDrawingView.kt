package com.inklayer.app.drawing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.inklayer.app.core.DrawingTool
import com.inklayer.app.core.InkPoint
import com.inklayer.app.core.InkStroke

/**
 * Transparent canvas that renders ink strokes and turns stylus MotionEvents into strokes via
 * [DrawingEngine]. Finger input is ignored by default so the S Pen remains the drawing tool and
 * accidental palm/finger touches don't leave marks.
 *
 * Finished ink is cached in one bitmap; each frame only draws the live stroke, the lasso
 * selection being dragged, and fading temporary ink on top of it.
 */
class OverlayDrawingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    val engine = DrawingEngine()

    var currentTool: DrawingTool = DrawingTool.PEN
        set(value) {
            if (field == DrawingTool.LASSO && value != DrawingTool.LASSO) clearSelection()
            if (value != DrawingTool.TEXT_SELECT) textMark = null
            field = value
        }
    var currentColor: Long = 0xFF3A86FF
    var currentWidth: Float = 6f
    var eraserMode: EraserMode = EraserMode.STROKE
    var acceptFingerInput: Boolean = false
    var onStrokeFinished: ((InkStroke) -> Unit)? = null
    /** A finished "select text" mark, in screen coordinates. */
    var onTextMarked: ((List<InkPoint>) -> Unit)? = null
    /** Called whenever the stroke list changes (stroke added/erased/moved, undo, redo, clear, load). */
    var onChanged: (() -> Unit)? = null

    private val density = resources.displayMetrics.density

    // ---- bitmap cache of finished ink ----
    private var inkCache: Bitmap? = null
    private var inkCanvas: Canvas? = null
    private var cachedRevision = -1
    private var cachedSelectionVersion = -1
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    // ---- temporary (fading) ink: kept apart from the engine, so it is never saved or undone ----
    private val tempStrokes = mutableListOf<InkStroke>()
    private var tempPoints: MutableList<InkPoint>? = null
    private var tempDrawing = false
    private var tempLastActivity = 0L

    // ---- "select text" mark ----
    private var textMark: MutableList<InkPoint>? = null

    // ---- lasso selection ----
    private var lassoPoints: MutableList<InkPoint>? = null
    private var selection: Set<String> = emptySet()
    private var selectionVersion = 0
    private val selectionBounds = RectF()
    private val deleteButton = RectF()
    private var draggingSelection = false
    private var ignoreUntilUp = false
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragDx = 0f
    private var dragDy = 0f

    private val accent = 0xFF4C9AFF.toInt()
    private val lassoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = accent
        pathEffect = DashPathEffect(floatArrayOf(8f * density, 6f * density), 0f)
    }
    private val textMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = accent
    }
    private val selectionFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x184C9AFF }
    private val buttonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF21B1C24.toInt() }
    private val buttonText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF6B6B.toInt()
        textSize = 14f * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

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
        if (effectiveTool == DrawingTool.LASSO) return handleLasso(event)
        if (effectiveTool == DrawingTool.TEXT_SELECT) return handleTextMark(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                engine.beginStroke(
                    event.x, event.y, event.pressure, event.getAxisValue(MotionEvent.AXIS_TILT),
                    currentColor, currentWidth, effectiveTool,
                    pressureSensitive = isStylus, eraserMode = eraserMode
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

    // ---- select text --------------------------------------------------------------------------

    private fun handleTextMark(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> textMark = mutableListOf(InkPoint(event.x, event.y))
            MotionEvent.ACTION_MOVE -> {
                val mark = textMark ?: return true
                for (i in 0 until event.historySize) mark += InkPoint(event.getHistoricalX(i), event.getHistoricalY(i))
                mark += InkPoint(event.x, event.y)
            }
            MotionEvent.ACTION_UP -> {
                val mark = textMark
                textMark = null
                if (mark != null) {
                    val loc = IntArray(2).also { getLocationOnScreen(it) }
                    onTextMarked?.invoke(mark.map { InkPoint(it.x + loc[0], it.y + loc[1]) })
                }
            }
            MotionEvent.ACTION_CANCEL -> textMark = null
            else -> return false
        }
        invalidate()
        return true
    }

    // ---- lasso --------------------------------------------------------------------------------

    private fun handleLasso(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                ignoreUntilUp = false
                if (selection.isNotEmpty()) {
                    when {
                        deleteButton.contains(event.x, event.y) -> {
                            engine.deleteStrokes(selection)
                            clearSelection()
                            ignoreUntilUp = true
                            onChanged?.invoke()
                        }
                        selectionBounds.contains(event.x, event.y) -> {
                            draggingSelection = true
                            dragStartX = event.x
                            dragStartY = event.y
                        }
                        else -> {
                            clearSelection()
                            lassoPoints = mutableListOf(InkPoint(event.x, event.y))
                        }
                    }
                } else {
                    lassoPoints = mutableListOf(InkPoint(event.x, event.y))
                }
            }
            MotionEvent.ACTION_MOVE -> when {
                ignoreUntilUp -> Unit
                draggingSelection -> {
                    dragDx = event.x - dragStartX
                    dragDy = event.y - dragStartY
                }
                else -> lassoPoints?.add(InkPoint(event.x, event.y))
            }
            MotionEvent.ACTION_UP -> {
                if (draggingSelection) {
                    draggingSelection = false
                    val dx = dragDx
                    val dy = dragDy
                    dragDx = 0f
                    dragDy = 0f
                    if (dx != 0f || dy != 0f) {
                        engine.moveStrokes(selection, dx, dy)
                        updateSelectionBounds()
                        onChanged?.invoke()
                    }
                } else {
                    lassoPoints?.let { points ->
                        selection = engine.strokesInside(points)
                        selectionVersion++
                        updateSelectionBounds()
                    }
                    lassoPoints = null
                }
                ignoreUntilUp = false
            }
            MotionEvent.ACTION_CANCEL -> {
                lassoPoints = null
                draggingSelection = false
                dragDx = 0f
                dragDy = 0f
            }
            else -> return false
        }
        invalidate()
        return true
    }

    private fun clearSelection() {
        if (selection.isEmpty() && lassoPoints == null) return
        selection = emptySet()
        selectionVersion++
        lassoPoints = null
        draggingSelection = false
        dragDx = 0f
        dragDy = 0f
        invalidate()
    }

    private fun updateSelectionBounds() {
        val selected = engine.currentStrokes().filter { it.id in selection }
        if (selected.isEmpty()) {
            selection = emptySet()
            selectionVersion++
            return
        }
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        var pad = 0f
        for (s in selected) {
            pad = maxOf(pad, s.width * if (s.tool == DrawingTool.HIGHLIGHTER) 2f else 0.8f)
            for (p in s.points) {
                minX = minOf(minX, p.x); minY = minOf(minY, p.y)
                maxX = maxOf(maxX, p.x); maxY = maxOf(maxY, p.y)
            }
        }
        pad += 10f * density
        selectionBounds.set(minX - pad, minY - pad, maxX + pad, maxY + pad)
        val w = 96f * density
        val h = 36f * density
        val gap = 10f * density
        val cx = selectionBounds.centerX()
        val top = if (selectionBounds.top - gap - h >= 0f) selectionBounds.top - gap - h else selectionBounds.bottom + gap
        deleteButton.set(cx - w / 2f, top, cx + w / 2f, top + h)
    }

    // ---- temporary ink ------------------------------------------------------------------------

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

    // ---- rendering ----------------------------------------------------------------------------

    /**
     * Brings the bitmap cache up to date. A single appended stroke is drawn onto it; anything else
     * (undo, erase, move, selection change) redraws it. Selected strokes are left out of the cache
     * so they can be drawn live while being dragged.
     */
    private fun refreshCache() {
        val cache = inkCache ?: return
        val c = inkCanvas ?: return
        val revision = engine.revision
        if (revision == cachedRevision && selectionVersion == cachedSelectionVersion) return
        val strokes = engine.currentStrokes()
        val appendOnly = selectionVersion == cachedSelectionVersion &&
            engine.lastAppendRevision == revision && cachedRevision == revision - 1
        if (appendOnly) {
            StrokeRenderer.drawStroke(c, strokes.last())
        } else {
            cache.eraseColor(Color.TRANSPARENT)
            for (s in strokes) if (s.id !in selection) StrokeRenderer.drawStroke(c, s)
        }
        cachedRevision = revision
        cachedSelectionVersion = selectionVersion
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        refreshCache()
        val cache = inkCache
        if (cache != null) canvas.drawBitmap(cache, 0f, 0f, bitmapPaint)
        else StrokeRenderer.draw(canvas, engine.currentStrokes().filter { it.id !in selection })

        if (selection.isNotEmpty()) drawSelection(canvas)
        lassoPoints?.let { pts ->
            if (pts.size > 1) canvas.drawPath(StrokeRenderer.smoothPath(pts), lassoPaint)
        }
        textMark?.let { pts ->
            if (pts.size > 1) canvas.drawPath(StrokeRenderer.smoothPath(pts), textMarkPaint)
        }
        engine.activeStroke()?.let { StrokeRenderer.drawStroke(canvas, it) }
        drawTemporary(canvas)
    }

    private fun drawSelection(canvas: Canvas) {
        canvas.save()
        canvas.translate(dragDx, dragDy)
        for (s in engine.currentStrokes()) if (s.id in selection) StrokeRenderer.drawStroke(canvas, s)
        val r = 12f * density
        canvas.drawRoundRect(selectionBounds, r, r, selectionFill)
        canvas.drawRoundRect(selectionBounds, r, r, lassoPaint)
        canvas.restore()
        if (!draggingSelection) {
            val h = deleteButton.height()
            canvas.drawRoundRect(deleteButton, h / 2f, h / 2f, buttonPaint)
            val textY = deleteButton.centerY() - (buttonText.descent() + buttonText.ascent()) / 2f
            canvas.drawText("Delete", deleteButton.centerX(), textY, buttonText)
        }
    }

    // ---- commands -----------------------------------------------------------------------------

    fun undo() {
        clearSelection()
        if (engine.undo()) invalidate()
        onChanged?.invoke()
    }

    fun redo() {
        clearSelection()
        if (engine.redo()) invalidate()
        onChanged?.invoke()
    }

    fun clearAll() {
        clearSelection()
        engine.clear()
        invalidate()
        onChanged?.invoke()
    }

    fun loadStrokes(strokes: List<InkStroke>) {
        clearSelection()
        engine.loadStrokes(strokes)
        invalidate()
    }

    companion object {
        private const val TEMP_HOLD_MS = 1500L
        private const val TEMP_FADE_MS = 600L
    }
}
