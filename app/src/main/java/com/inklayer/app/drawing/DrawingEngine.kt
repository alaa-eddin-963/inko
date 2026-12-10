package com.inklayer.app.drawing

import com.inklayer.app.core.DrawingTool
import com.inklayer.app.core.InkPoint
import com.inklayer.app.core.InkStroke
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** How the eraser behaves: remove whole strokes it touches, or only the parts it rubs over. */
enum class EraserMode { STROKE, PARTIAL }

/**
 * Holds the authoritative list of strokes for a drawing surface and implements undo/redo.
 * Deliberately free of any Android View / Canvas dependency so it can be unit tested in plain JVM.
 *
 * Undo works on snapshots: every change (new stroke, erase, move, delete, clear) pushes the
 * previous stroke list, so each one is a single undo step. Strokes are immutable, so a snapshot
 * only copies references.
 */
class DrawingEngine {

    private var strokes: List<InkStroke> = emptyList()
    private val undoStack = ArrayDeque<List<InkStroke>>()
    private val redoStack = ArrayDeque<List<InkStroke>>()

    private var activePoints: MutableList<InkPoint>? = null
    private var activeColor: Long = 0xFF000000
    private var activeWidth: Float = 6f
    private var activeTool: DrawingTool = DrawingTool.PEN
    private var activePressure = false
    private var activeEraserMode = EraserMode.STROKE

    /** Number of times the stroke list changed; renderers use it to know when to redraw. */
    var revision: Int = 0
        private set

    /** Equals [revision] when the last change only appended one stroke at the end. */
    var lastAppendRevision: Int = -1
        private set

    fun currentStrokes(): List<InkStroke> = strokes

    fun canUndo(): Boolean = undoStack.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun beginStroke(
        x: Float, y: Float, pressure: Float, tilt: Float, color: Long, width: Float, tool: DrawingTool,
        pressureSensitive: Boolean = false,
        eraserMode: EraserMode = EraserMode.STROKE
    ) {
        activePressure = pressureSensitive
        activeColor = color
        activeWidth = width
        activeTool = tool
        activeEraserMode = eraserMode
        activePoints = mutableListOf(InkPoint(x, y, pressure, tilt))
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
        if (activeTool == DrawingTool.ERASER) {
            val radius = eraserRadius(activeWidth)
            val erased = when (activeEraserMode) {
                EraserMode.STROKE -> eraseWholeStrokes(strokes, points, radius)
                EraserMode.PARTIAL -> erasePartially(strokes, points, radius)
            }
            if (erased != strokes) commit(erased)
        } else {
            commit(strokes + stroke)
            lastAppendRevision = revision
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
        val previous = undoStack.removeLastOrNull() ?: return false
        redoStack.addLast(strokes)
        strokes = previous
        revision++
        return true
    }

    fun redo(): Boolean {
        val next = redoStack.removeLastOrNull() ?: return false
        undoStack.addLast(strokes)
        strokes = next
        revision++
        return true
    }

    /** Removes all strokes. Undoable. */
    fun clear() {
        if (strokes.isNotEmpty()) commit(emptyList())
    }

    fun loadStrokes(initial: List<InkStroke>) {
        strokes = initial.toList()
        undoStack.clear()
        redoStack.clear()
        revision++
    }

    // ---- selection (lasso) ----------------------------------------------------------------------

    /** Ids of strokes whose points lie mostly inside [polygon] (a closed lasso path). */
    fun strokesInside(polygon: List<InkPoint>): Set<String> {
        if (polygon.size < 3) return emptySet()
        return strokes.filter { stroke ->
            val inside = stroke.points.count { pointInPolygon(it.x, it.y, polygon) }
            inside * 2 >= stroke.points.size
        }.map { it.id }.toSet()
    }

    /** Moves the given strokes by (dx, dy) as one undoable step. */
    fun moveStrokes(ids: Set<String>, dx: Float, dy: Float) {
        if (ids.isEmpty() || (dx == 0f && dy == 0f)) return
        commit(strokes.map { s ->
            if (s.id in ids) s.copy(points = s.points.map { it.copy(x = it.x + dx, y = it.y + dy) }) else s
        })
    }

    /** Deletes the given strokes as one undoable step. */
    fun deleteStrokes(ids: Set<String>) {
        if (ids.isEmpty()) return
        commit(strokes.filterNot { it.id in ids })
    }

    private fun commit(newStrokes: List<InkStroke>) {
        undoStack.addLast(strokes)
        if (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        redoStack.clear()
        strokes = newStrokes
        revision++
    }

    companion object {
        private const val MAX_UNDO = 200

        /** Eraser reach around the pen tip, matching what the live eraser wipes visually. */
        fun eraserRadius(width: Float): Float = max(12f, width * 1.5f)

        /** Removes every stroke that the eraser path comes within [radius] of. */
        internal fun eraseWholeStrokes(strokes: List<InkStroke>, eraser: List<InkPoint>, radius: Float): List<InkStroke> {
            val path = resample(eraser, radius / 2f)
            return strokes.filterNot { stroke -> touches(stroke, path, radius) }
        }

        /**
         * Cuts away only the parts of strokes under the eraser path: hit strokes are resampled
         * densely, the covered points removed, and each remaining run becomes its own stroke.
         */
        internal fun erasePartially(strokes: List<InkStroke>, eraser: List<InkPoint>, radius: Float): List<InkStroke> {
            val path = resample(eraser, radius / 2f)
            val result = ArrayList<InkStroke>(strokes.size)
            for (stroke in strokes) {
                if (!touches(stroke, path, radius)) {
                    result += stroke
                    continue
                }
                val dense = resample(stroke.points, radius / 3f)
                var run = ArrayList<InkPoint>()
                fun flush() {
                    if (run.size >= 2) result += stroke.copy(id = UUID.randomUUID().toString(), points = run)
                    run = ArrayList()
                }
                for (p in dense) {
                    if (path.any { e -> hypot(p.x - e.x, p.y - e.y) <= radius }) flush() else run += p
                }
                flush()
            }
            return result
        }

        private fun touches(stroke: InkStroke, eraser: List<InkPoint>, radius: Float): Boolean {
            val pts = stroke.points
            if (pts.isEmpty()) return false
            // Cheap bounding-box rejection first.
            var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
            for (p in pts) { minX = min(minX, p.x); minY = min(minY, p.y); maxX = max(maxX, p.x); maxY = max(maxY, p.y) }
            val reach = radius + stroke.width
            val near = eraser.filter { e ->
                e.x >= minX - reach && e.x <= maxX + reach && e.y >= minY - reach && e.y <= maxY + reach
            }
            if (near.isEmpty()) return false
            for (e in near) {
                if (pts.size == 1 && hypot(pts[0].x - e.x, pts[0].y - e.y) <= reach) return true
                for (i in 1 until pts.size) {
                    if (distanceToSegment(e.x, e.y, pts[i - 1], pts[i]) <= radius + stroke.width / 2f) return true
                }
            }
            return false
        }

        private fun distanceToSegment(x: Float, y: Float, a: InkPoint, b: InkPoint): Float {
            val dx = b.x - a.x
            val dy = b.y - a.y
            val len2 = dx * dx + dy * dy
            if (len2 == 0f) return hypot(x - a.x, y - a.y)
            val t = (((x - a.x) * dx + (y - a.y) * dy) / len2).coerceIn(0f, 1f)
            return hypot(x - (a.x + t * dx), y - (a.y + t * dy))
        }

        /** Inserts points so no two neighbours are more than [spacing] apart. */
        internal fun resample(points: List<InkPoint>, spacing: Float): List<InkPoint> {
            if (points.size < 2 || spacing <= 0f) return points
            val out = ArrayList<InkPoint>(points.size * 2)
            out += points[0]
            for (i in 1 until points.size) {
                val a = points[i - 1]
                val b = points[i]
                val steps = (hypot(b.x - a.x, b.y - a.y) / spacing).toInt()
                for (s in 1..steps) {
                    val t = s.toFloat() / (steps + 1)
                    out += InkPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.pressure + (b.pressure - a.pressure) * t, b.tilt)
                }
                out += b
            }
            return out
        }

        internal fun pointInPolygon(x: Float, y: Float, poly: List<InkPoint>): Boolean {
            var inside = false
            var j = poly.size - 1
            for (i in poly.indices) {
                val pi = poly[i]
                val pj = poly[j]
                if ((pi.y > y) != (pj.y > y) && x < (pj.x - pi.x) * (y - pi.y) / (pj.y - pi.y) + pi.x) inside = !inside
                j = i
            }
            return inside
        }
    }
}
