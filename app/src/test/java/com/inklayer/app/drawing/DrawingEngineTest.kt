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
    fun `clear removes all strokes and redo history`() {
        val engine = DrawingEngine()
        engine.beginStroke(0f, 0f, 1f, 0f, 0xFF000000, 4f, DrawingTool.PEN)
        engine.extendStroke(10f, 10f, 1f, 0f)
        engine.endStroke()
        engine.clear()

        assertEquals(0, engine.currentStrokes().size)
        assertFalse(engine.canUndo())
        assertFalse(engine.canRedo())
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
}
