package com.inklayer.app.overlay

import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inklayer.app.core.DrawingTool
import com.inklayer.app.drawing.EraserMode
import kotlinx.coroutines.delay

private val BarColor = Color(0xF21B1C24)
private val DividerColor = Color(0x22FFFFFF)
private val IconColor = Color(0xFFE8E8F0)
private val MutedColor = Color(0x66E8E8F0)
private val Accent = Color(0xFF4C9AFF)
private val AccentSoft = Color(0x334C9AFF)
private val Danger = Color(0xFFFF6B6B)

/**
 * The floating toolbar shown while InkLayer is active. Lives in its own overlay window that is
 * always stacked ABOVE the drawing surface, so the S Pen can always reach it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FloatingToolbar(
    state: ToolbarState,
    onAction: (ToolbarAction) -> Unit,
    onDragHandle: (MotionEvent) -> Boolean
) {
    val vertical = state.vertical
    val bar: @Composable () -> Unit = {
        Box(
            Modifier
                .shadow(12.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(BarColor)
                .padding(6.dp)
        ) {
            Stack(vertical) {
                // Drag handle: raw MotionEvents so the window can follow the pen without jitter.
                Box(
                    Modifier
                        .size(width = if (vertical) 44.dp else 28.dp, height = if (vertical) 28.dp else 44.dp)
                        .pointerInteropFilter { onDragHandle(it) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.DragIndicator, "Move toolbar", tint = MutedColor)
                }

                ModeToggle(state.mode == OverlayMode.WRITING, vertical) { onAction(ToolbarAction.ToggleMode) }
                Divider(vertical)

                val drawing = state.mode == OverlayMode.WRITING
                ToolButton(Icons.Filled.Edit, "Pen", selected = drawing && state.tool == DrawingTool.PEN) {
                    onAction(ToolbarAction.SelectTool(DrawingTool.PEN))
                }
                ToolButton(Icons.Filled.BorderColor, "Highlighter", selected = drawing && state.tool == DrawingTool.HIGHLIGHTER) {
                    onAction(ToolbarAction.SelectTool(DrawingTool.HIGHLIGHTER))
                }
                ToolButton(Icons.Filled.AutoAwesome, "Temporary pen (fades away)", selected = drawing && state.tool == DrawingTool.TEMPORARY) {
                    onAction(ToolbarAction.SelectTool(DrawingTool.TEMPORARY))
                }
                ToolButton(Icons.Filled.AutoFixNormal, "Eraser (tap again for options)", selected = drawing && state.tool == DrawingTool.ERASER) {
                    if (drawing && state.tool == DrawingTool.ERASER) {
                        state.panel = if (state.panel == ToolbarPanel.ERASER) ToolbarPanel.NONE else ToolbarPanel.ERASER
                    } else {
                        onAction(ToolbarAction.SelectTool(DrawingTool.ERASER))
                    }
                }
                ToolButton(Icons.Filled.HighlightAlt, "Lasso: circle ink to move or delete it", selected = drawing && state.tool == DrawingTool.LASSO) {
                    onAction(ToolbarAction.SelectTool(DrawingTool.LASSO))
                }
                ToolButton(Icons.Filled.DocumentScanner, "Select text: circle, underline or tap it", selected = drawing && state.tool == DrawingTool.TEXT_SELECT) {
                    onAction(ToolbarAction.SelectTool(DrawingTool.TEXT_SELECT))
                }
                // Current colour + size; opens the style panel.
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (state.panel == ToolbarPanel.STYLE) AccentSoft else Color.Transparent)
                        .clickable {
                            state.panel = if (state.panel == ToolbarPanel.STYLE) ToolbarPanel.NONE else ToolbarPanel.STYLE
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val dot = (10 + state.widthIndex * 4).dp
                    Box(
                        Modifier
                            .size(dot)
                            .clip(CircleShape)
                            .background(Color(state.color))
                            .border(1.5.dp, Color(0x88FFFFFF), CircleShape)
                    )
                }
                Divider(vertical)

                ToolButton(Icons.AutoMirrored.Filled.Undo, "Undo", enabled = state.canUndo) { onAction(ToolbarAction.Undo) }
                ToolButton(Icons.AutoMirrored.Filled.Redo, "Redo", enabled = state.canRedo) { onAction(ToolbarAction.Redo) }
                Divider(vertical)

                ToolButton(Icons.Filled.MoreHoriz, "More", selected = state.panel == ToolbarPanel.MORE) {
                    state.panel = if (state.panel == ToolbarPanel.MORE) ToolbarPanel.NONE else ToolbarPanel.MORE
                }
                ToolButton(Icons.Filled.Close, "Close toolbar") { onAction(ToolbarAction.Close) }
            }
        }
    }

    Box(Modifier.padding(8.dp)) { bar() }
}

/**
 * The colour/size panel or the "more" menu. Shown in its OWN overlay window next to the toolbar,
 * so opening it never resizes or moves the toolbar window.
 */
@Composable
fun ToolbarPanelContent(state: ToolbarState, onAction: (ToolbarAction) -> Unit) {
    if (state.panel == ToolbarPanel.NONE) return
    Box(Modifier.padding(8.dp)) {
        Box(
            Modifier
                .shadow(12.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(BarColor)
                .padding(12.dp)
        ) {
            when (state.panel) {
                ToolbarPanel.STYLE -> StylePanel(state, onAction)
                ToolbarPanel.MORE -> MorePanel(onAction)
                ToolbarPanel.ERASER -> EraserPanel(state, onAction)
                ToolbarPanel.NONE -> Unit
            }
        }
    }
}

@Composable
private fun Stack(vertical: Boolean, content: @Composable () -> Unit) {
    if (vertical) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) { content() }
    }
}

@Composable
private fun Divider(vertical: Boolean) {
    Box(
        Modifier
            .padding(if (vertical) 0.dp else 4.dp, if (vertical) 4.dp else 0.dp)
            .size(width = if (vertical) 28.dp else 1.dp, height = if (vertical) 1.dp else 28.dp)
            .background(DividerColor)
    )
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (selected) AccentSoft else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = when {
                !enabled -> MutedColor
                selected -> Accent
                else -> IconColor
            },
            modifier = Modifier.size(22.dp)
        )
    }
}

/** Big, labelled Draw / Touch switch so it is always obvious whether the pen will write. */
@Composable
private fun ModeToggle(drawing: Boolean, vertical: Boolean, onClick: () -> Unit) {
    val bg = if (drawing) Accent else Color(0x33FFFFFF)
    val content: @Composable () -> Unit = {
        Icon(
            if (drawing) Icons.Filled.Edit else Icons.Filled.TouchApp,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        Text(
            if (drawing) "Draw" else "Touch",
            color = Color.White,
            fontSize = if (vertical) 10.sp else 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .then(if (vertical) Modifier.size(44.dp, 52.dp) else Modifier.height(40.dp).padding(horizontal = 12.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (vertical) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
        }
    }
}

@Composable
private fun StylePanel(state: ToolbarState, onAction: (ToolbarAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelLabel("Colour")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolbarState.PALETTE.forEach { c ->
                val selected = c == state.color
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .border(2.dp, if (selected) Accent else Color.Transparent, CircleShape)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(Color(c))
                        .border(1.dp, Color(0x55FFFFFF), CircleShape)
                        .clickable { onAction(ToolbarAction.SelectColor(c)) }
                )
            }
        }
        PanelLabel("Size")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolbarState.WIDTHS.forEachIndexed { i, _ ->
                val selected = i == state.widthIndex
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (selected) AccentSoft else Color(0x14FFFFFF))
                        .clickable { onAction(ToolbarAction.SelectWidth(i)) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size((6 + i * 5).dp)
                            .clip(CircleShape)
                            .background(if (selected) Accent else IconColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun EraserPanel(state: ToolbarState, onAction: (ToolbarAction) -> Unit) {
    Column(Modifier.width(IntrinsicSize.Max).widthIn(min = 220.dp)) {
        PanelLabel("Eraser")
        Spacer(Modifier.height(4.dp))
        MenuItem(
            Icons.Filled.AutoFixNormal,
            "Whole stroke",
            tint = if (state.eraserMode == EraserMode.STROKE) Accent else IconColor
        ) { onAction(ToolbarAction.SelectEraserMode(EraserMode.STROKE)) }
        MenuItem(
            Icons.Filled.ContentCut,
            "Partial (only what you rub)",
            tint = if (state.eraserMode == EraserMode.PARTIAL) Accent else IconColor
        ) { onAction(ToolbarAction.SelectEraserMode(EraserMode.PARTIAL)) }
    }
}

@Composable
private fun MorePanel(onAction: (ToolbarAction) -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    LaunchedEffect(confirmClear) {
        if (confirmClear) { delay(3000); confirmClear = false }
    }
    Column(Modifier.width(IntrinsicSize.Max).widthIn(min = 220.dp)) {
        MenuItem(Icons.Filled.StickyNote2, "New sticky note") { onAction(ToolbarAction.StickyNote) }
        MenuItem(Icons.Filled.Screenshot, "Save screenshot") { onAction(ToolbarAction.Save) }
        MenuItem(Icons.Filled.MenuBook, "Add vocabulary word") { onAction(ToolbarAction.Vocabulary) }
        MenuItem(Icons.Filled.ContentPaste, "Translate or save copied text") { onAction(ToolbarAction.SaveClipboard) }
        MenuItem(
            Icons.Filled.DeleteSweep,
            if (confirmClear) "Tap again to clear all ink" else "Clear all ink",
            tint = if (confirmClear) Danger else IconColor
        ) {
            if (confirmClear) { confirmClear = false; onAction(ToolbarAction.ClearAll) } else confirmClear = true
        }
        Box(Modifier.padding(vertical = 4.dp).height(1.dp).fillMaxWidth().background(DividerColor))
        MenuItem(Icons.Filled.PowerSettingsNew, "Turn off InkLayer", tint = Danger) { onAction(ToolbarAction.TurnOff) }
    }
}

@Composable
private fun MenuItem(icon: ImageVector, label: String, tint: Color = IconColor, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = tint, fontSize = 14.sp)
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(text.uppercase(), color = MutedColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
}
