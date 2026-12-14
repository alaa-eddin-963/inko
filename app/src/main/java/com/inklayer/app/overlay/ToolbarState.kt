package com.inklayer.app.overlay

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.inklayer.app.core.DrawingTool
import com.inklayer.app.drawing.EraserMode

/** Which extra panel is unfolded under (or beside) the main toolbar row. */
enum class ToolbarPanel { NONE, STYLE, MORE, ERASER }

/** Everything the floating toolbar can ask the overlay service to do. */
sealed interface ToolbarAction {
    data class SelectTool(val tool: DrawingTool) : ToolbarAction
    data class SelectColor(val color: Long) : ToolbarAction
    data class SelectWidth(val index: Int) : ToolbarAction
    data class SelectEraserMode(val mode: EraserMode) : ToolbarAction
    data object Undo : ToolbarAction
    data object Redo : ToolbarAction
    data object ToggleMode : ToolbarAction
    data object Expand : ToolbarAction
    data object Wake : ToolbarAction
    data object Close : ToolbarAction
    data object StickyNote : ToolbarAction
    data object Save : ToolbarAction
    data object Vocabulary : ToolbarAction
    data object SaveClipboard : ToolbarAction
    data object ClearAll : ToolbarAction
    data object TurnOff : ToolbarAction
}

/**
 * Observable UI state of the floating toolbar. The overlay service is the only writer; the
 * Compose toolbar only reads it and reports [ToolbarAction]s back.
 */
class ToolbarState {
    var mode by mutableStateOf(OverlayMode.HIDDEN)
    var tool by mutableStateOf(DrawingTool.PEN)
    var color by mutableStateOf(PALETTE.first())
    var widthIndex by mutableIntStateOf(1)
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    var panel by mutableStateOf(ToolbarPanel.NONE)
    var vertical by mutableStateOf(false)
    var look by mutableStateOf(ToolbarLook(ToolbarSize.FULL))
    /** True when the toolbar rests at the right edge of the screen, false for the left one. */
    var onRight by mutableStateOf(true)
    var eraserMode by mutableStateOf(EraserMode.STROKE)

    val width: Float get() = WIDTHS[widthIndex]

    companion object {
        val PALETTE = listOf(
            0xFF3A86FF, 0xFF1A1A2E, 0xFFFFFFFF, 0xFFFF5A5F,
            0xFFFF9F1C, 0xFFFFD93D, 0xFF2EC4B6, 0xFF9B5DE5
        )
        val WIDTHS = floatArrayOf(3f, 6f, 10f, 16f)
    }
}
