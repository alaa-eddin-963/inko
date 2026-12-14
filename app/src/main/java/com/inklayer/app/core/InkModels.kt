package com.inklayer.app.core

import java.util.UUID

enum class DrawingTool {
    PEN,
    HIGHLIGHTER,
    ERASER,
    /** Ink that fades away by itself shortly after you stop writing; never saved or undoable. */
    TEMPORARY,
    /** Selection tool: circle ink to move or delete it. Never stored as a stroke. */
    LASSO,
    /** Marks text on the screen underneath to open it in the meaning card. Never stored as a stroke. */
    TEXT_SELECT
}

data class InkPoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
    val tilt: Float = 0f
)

data class InkStroke(
    val id: String = UUID.randomUUID().toString(),
    val points: List<InkPoint>,
    val color: Long,
    val width: Float,
    val tool: DrawingTool,
    val createdAt: Long = System.currentTimeMillis(),
    /** Drawn with a pressure-sensitive pen: width follows pen pressure. False for older strokes. */
    val pressureSensitive: Boolean = false
)

/** One screen's worth of strokes, independent of any rendered bitmap. */
data class InkPage(
    val id: String = UUID.randomUUID().toString(),
    val strokes: List<InkStroke> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)
