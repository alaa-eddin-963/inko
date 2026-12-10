package com.inklayer.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class StrokeSerializerTest {

    @Test
    fun `round-trips a list of strokes through JSON`() {
        val strokes = listOf(
            InkStroke(
                id = "a",
                points = listOf(InkPoint(1f, 2f, 0.5f, 0f), InkPoint(3f, 4f, 0.8f, 10f)),
                color = 0xFF7C6CFF,
                width = 6f,
                tool = DrawingTool.PEN,
                createdAt = 1000L
            ),
            InkStroke(
                id = "b",
                points = listOf(InkPoint(0f, 0f, 1f, 0f)),
                color = 0xFFFF0000,
                width = 10f,
                tool = DrawingTool.HIGHLIGHTER,
                createdAt = 2000L
            )
        )

        val json = StrokeSerializer.toJson(strokes)
        val restored = StrokeSerializer.fromJson(json)

        assertEquals(strokes, restored)
    }

    @Test
    fun `blank json returns an empty list`() {
        assertEquals(emptyList<InkStroke>(), StrokeSerializer.fromJson(""))
    }
}
