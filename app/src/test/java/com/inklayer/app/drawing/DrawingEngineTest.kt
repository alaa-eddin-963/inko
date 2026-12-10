package com.inklayer.app.drawing

import com.inklayer.app.core.DrawingTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingEngineTest {

    @Test
    fun `stroke with multiple points is recorded`() {
        val engine = DrawingEngine()
        engine.beginStroke(0f, 0f, 1f, 0f, 0xFF000000, 4f, DrawingTool.PEN)
        engine.extendStroke(10f, 10f, 1f, 0f)
        engine.extendStroke(20f, 20f, 1f, 0f)
        val stroke = engine.endStroke()

        assertTrue(stroke != null)
        assertEquals(3, stroke!!.points.size)
        assertEquals(1, engine.currentStrokes().size)
    }

    @Test
    fun `undo removes the last stroke and redo restores it`() {
        val engine = DrawingEngine()
        engine.beginStroke(0f, 0f, 1f, 0f, 0xFF000000, 4f, DrawingTool.PEN)
        engine.extendStroke(10f, 10f, 1f, 0f)
        engine.endStroke()

        assertEquals(1, engine.currentStrokes().size)
        assertTrue(engine.undo())
        assertEquals(0, engine.currentStrokes().size)
        assertTrue(engine.redo())
        assertEquals(1, engine.currentStrokes().size)
    }

    @Test
    fun `undo on empty engine returns false`() {
        val engine = DrawingEngine()
        assertFalse(engine.undo())
    }

    @Test
    fun `starting a new stroke clears the redo stack`() {
        val engine = DrawingEngine()
        engine.beginStroke(0f, 0f, 1f, 0f, 0xFF000000, 4f, DrawingTool.PEN)
        engine.extendStroke(10f, 10f, 1f, 0f)
        engine.endStroke()
        engine.undo()
        assertTrue(engine.canRedo())

        engine.beginStroke(5f, 5f, 1f, 0f, 0xFF000000, 4f, DrawingTool.PEN)
        engine.extendStroke(15f, 15f, 1f, 0f)
        engine.endStroke()

        assertFalse(engine.canRedo())
    }

    @Test
    fun `clear removes all strokes and can be undone`() {
        val engine = DrawingEngine()
        engine.beginStroke(0f, 0f, 1f, 0f, 0xFF000000, 4f, DrawingTool.PEN)
        engine.extendStroke(10f, 10f, 1f, 0f)
        engine.endStroke()
        engine.clear()

        assertEquals(0, engine.currentStrokes().size)
        assertFalse(engine.canRedo())
        assertTrue(engine.undo())
        assertEquals(1, engine.currentStrokes().size)
    }

    @Test
    fun `eraser stroke removes intersecting pen strokes`() {
        val engine = DrawingEngine()
        engine.beginStroke(0f, 0f, 1f, 0f, 0xFF000000, 4f, DrawingTool.PEN)
        engine.extendStroke(100f, 0f, 1f, 0f)
        engine.endStroke()
        assertEquals(1, engine.currentStrokes().size)

        engine.beginStroke(0f, 0f, 1f, 0f, 0xFF000000, 20f, DrawingTool.ERASER)
        engine.extendStroke(1f, 0f, 1f, 0f)
        engine.endStroke()

        assertEquals(0, engine.currentStrokes().size)
    }

    @Test
    fun `loadStrokes replaces engine state`() {
        val engine = DrawingEngine()
        engine.beginStroke(0f, 0f, 1f, 0f, 0xFF000000, 4f, DrawingTool.PEN)
        engine.extendStroke(10f, 10f, 1f, 0f)
        val stroke = engine.endStroke()!!

        val fresh = DrawingEngine()
        fresh.loadStrokes(listOf(stroke))
        assertEquals(1, fresh.currentStrokes().size)
        assertFalse(fresh.canRedo())
    }

    @Test
    fun `pressure flag and active stroke snapshot`() {
        val engine = DrawingEngine()
        engine.beginStroke(0f, 0f, 0.3f, 0f, 0xFF000000, 4f, DrawingTool.PEN, pressureSensitive = true)
        engine.extendStroke(5f, 5f, 0.8f, 0f)

        val live = engine.activeStroke()
        assertEquals(2, live!!.points.size)
        assertTrue(live.pressureSensitive)

        val done = engine.endStroke()
        assertTrue(done!!.pressureSensitive)
        assertEquals(null, engine.activeStroke())
    }

    @Test
    fun `revision changes on every edit of the stroke list`() {
        val engine = DrawingEngine()
        val r0 = engine.revision
        engine.beginStroke(0f, 0f, 1f, 0f, 0xFF000000, 4f, DrawingTool.PEN)
        engine.extendStroke(1f, 1f, 1f, 0f)
        engine.endStroke()
        val r1 = engine.revision
        assertTrue(r1 > r0)
        engine.undo()
        assertTrue(engine.revision > r1)
        val r2 = engine.revision
        engine.redo()
        assertTrue(engine.revision > r2)
        val r3 = engine.revision
        engine.clear()
        assertTrue(engine.revision > r3)
    }

    private fun line(engine: DrawingEngine, x0: Float, y0: Float, x1: Float, y1: Float, tool: DrawingTool = DrawingTool.PEN, width: Float = 4f, mode: EraserMode = EraserMode.STROKE) {
        engine.beginStroke(x0, y0, 1f, 0f, 0xFF000000, width, tool, eraserMode = mode)
        engine.extendStroke(x1, y1, 1f, 0f)
        engine.endStroke()
    }

    @Test
    fun `erasing is undoable`() {
        val engine = DrawingEngine()
        line(engine, 0f, 0f, 100f, 0f)
        line(engine, 50f, -20f, 50f, 20f, DrawingTool.ERASER, width = 10f)
        assertEquals(0, engine.currentStrokes().size)
        assertTrue(engine.undo())
        assertEquals(1, engine.currentStrokes().size)
    }

    @Test
    fun `eraser crossing a long segment between two samples still hits it`() {
        val engine = DrawingEngine()
        line(engine, 0f, 0f, 1000f, 0f) // only two points, far apart
        line(engine, 500f, -30f, 500f, 30f, DrawingTool.ERASER, width = 10f)
        assertEquals(0, engine.currentStrokes().size)
    }

    @Test
    fun `partial eraser splits a stroke in two`() {
        val engine = DrawingEngine()
        line(engine, 0f, 0f, 1000f, 0f)
        line(engine, 500f, -30f, 500f, 30f, DrawingTool.ERASER, width = 10f, mode = EraserMode.PARTIAL)
        val parts = engine.currentStrokes()
        assertEquals(2, parts.size)
        assertTrue(parts.all { s -> s.points.none { it.x in 490f..510f } })
        assertTrue(parts.any { s -> s.points.any { it.x < 100f } })
        assertTrue(parts.any { s -> s.points.any { it.x > 900f } })
    }

    @Test
    fun `lasso selects enclosed strokes and move and delete are undoable`() {
        val engine = DrawingEngine()
        line(engine, 10f, 10f, 20f, 20f)      // inside
        line(engine, 200f, 200f, 210f, 210f)  // outside
        val square = listOf(
            com.inklayer.app.core.InkPoint(0f, 0f), com.inklayer.app.core.InkPoint(50f, 0f),
            com.inklayer.app.core.InkPoint(50f, 50f), com.inklayer.app.core.InkPoint(0f, 50f)
        )
        val selected = engine.strokesInside(square)
        assertEquals(1, selected.size)

        engine.moveStrokes(selected, 100f, 0f)
        val moved = engine.currentStrokes().first { it.id in selected }
        assertEquals(110f, moved.points.first().x, 0.001f)

        engine.deleteStrokes(selected)
        assertEquals(1, engine.currentStrokes().size)
        assertTrue(engine.undo())
        assertTrue(engine.undo())
        assertEquals(10f, engine.currentStrokes().first { it.id in selected }.points.first().x, 0.001f)
    }
}
