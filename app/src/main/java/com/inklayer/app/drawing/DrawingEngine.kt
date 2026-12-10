package com.inklayer.app.drawing

import com.inklayer.app.core.DrawingTool
import com.inklayer.app.core.InkPoint
import com.inklayer.app.core.InkStroke
import java.util.UUID

/**
 * Holds the authoritative list of strokes for a drawing surface and implements undo/redo.
 * Deliberately free of any Android View / Canvas dependency so it can be unit tested in plain JVM.
 */
class DrawingEngine {

    private val strokes = mutableListOf<InkStroke>()
    private val redoStack = mutableListOf<InkStroke>()

    private var activePoints: MutableList<InkPoint>? = null
    private var activeColor: Long = 0xFF000000
    private var activeWidth: Float = 6f
    private var activeTool: DrawingTool = DrawingTool.PEN
    private var activePressure = false

    /** Number of times the stroke list changed; renderers use it to know when to redraw. */
    var revision: Int = 0
        private set

    fun currentStrokes(): List<InkStroke> = strokes.toList()

    fun canUndo(): Boolean = strokes.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun beginStroke(
        x: Float, y: Float, pressure: Float, tilt: Float, color: Long, width: Float, tool: DrawingTool,
        pressureSensitive: Boolean = false
    ) {
        activePressure = pressureSensitive
        activeColor = color
        activeWidth = width
        activeTool = tool
        activePoints = mutableListOf(InkPoint(x, y, pressure, tilt))
        redoStack.clear()
    }

    fun extendStroke(x: Float, y: Float, pressure: Float, tilt: Float) {
        activePoints?.add(InkPoint(x, y, pressure, tilt))
    }

    /** Returns the finished stroke, or null if the stroke had fewer than 2 points (a tap). */
    fun endStroke(): InkStroke? {
        val points = activePoints ?: return null
        activePoints = null
        if (points.size < 2) {
            // keep single dots as a tiny 2-point stroke so taps still render
            if (points.size == 1) points.add(points[0])
            else return null
        }
        val stroke = InkStroke(
            id = UUID.randomUUID().toString(),
            points = points,
            color = activeColor,
            width = activeWidth,
            tool = activeTool,
            pressureSensitive = activePressure
        )
        revision++
        if (activeTool == DrawingTool.ERASER) {
            eraseIntersecting(stroke)
        } else {
            strokes.add(stroke)
        }
        return stroke
    }

    /** The stroke being drawn right now (a snapshot), or null. */
    fun activeStroke(): InkStroke? {
        val points = activePoints ?: return null
        return InkStroke(
            id = "active", points = points.toList(), color = activeColor, width = activeWidth,
            tool = activeTool, pressureSensitive = activePressure
        )
    }

    fun cancelStroke() {
        activePoints = null
    }

    fun undo(): Boolean {
        if (strokes.isEmpty()) return false
        redoStack.add(strokes.removeAt(strokes.size - 1))
        revision++
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        strokes.add(redoStack.removeAt(redoStack.size - 1))
        revision++
        return true
    }

    fun clear() {
        strokes.clear()
        redoStack.clear()
        revision++
    }

    fun loadStrokes(initial: List<InkStroke>) {
        strokes.clear()
        strokes.addAll(initial)
        redoStack.clear()
        revision++
    }

    /** Simple radius-based erase: removes any stroke with a point within [eraseRadius] of the eraser path. */
    private fun eraseIntersecting(eraserStroke: InkStroke, eraseRadius: Float = 24f) {
        val toRemove = strokes.filter { stroke ->
            stroke.points.any { p ->
                eraserStroke.points.any { e ->
                    val dx = p.x - e.x
                    val dy = p.y - e.y
                    dx * dx + dy * dy <= eraseRadius * eraseRadius
                }
            }
        }
        strokes.removeAll(toRemove)
    }
}
