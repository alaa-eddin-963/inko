package com.inklayer.app.sticky

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.inklayer.app.data.StickyNote
import com.inklayer.app.drawing.OverlayDrawingView
import kotlin.math.abs
import kotlin.math.max

/**
 * A single floating, draggable, resizable handwritten sticky note. Each note is its own
 * WindowManager window so it can be positioned, minimized and closed independently of the
 * full-screen annotation overlay.
 */
class StickyNoteWindow(
    context: Context,
    private val windowManager: WindowManager,
    var note: StickyNote,
    val layoutParams: WindowManager.LayoutParams,
    private val onChanged: (StickyNote) -> Unit,
    private val onClosed: (StickyNote) -> Unit
) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    val drawingView = OverlayDrawingView(context).apply {
        acceptFingerInput = true
        currentColor = 0xFF1A1A2E
        currentWidth = 4f
    }
    private val header = LinearLayout(context)
    private val body = FrameLayout(context)
    private var minimized = note.isMinimized

    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false

    init {
        orientation()
        background = GradientDrawable().apply {
            setColor(note.colorArgb.toInt())
            cornerRadius = 10 * density
        }
        addView(buildHeader())
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            topMargin = (36 * density).toInt()
        })
        body.addView(drawingView, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        drawingView.loadStrokes(note.strokes)
        drawingView.onStrokeFinished = { persist() }
        addView(buildResizeHandle())
        applyMinimizedState()
    }

    private fun orientation() {
        setPadding(0, 0, 0, 0)
    }

    private fun buildHeader(): View {
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (36 * density).toInt())
        header.setPadding((6 * density).toInt(), 0, (6 * density).toInt(), 0)

        header.addView(iconButton("📌") { togglePin() })
        val spacer = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }
        header.addView(spacer)
        header.addView(iconButton("—") { toggleMinimize() })
        header.addView(iconButton("✕") { close() })

        header.setOnTouchListener { _, event -> handleDrag(event) }
        return header
    }

    private fun iconButton(label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            textSize = 14f
            setTextColor(Color.BLACK)
            val size = (28 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size)
            gravity = Gravity.CENTER
            setOnClickListener { onClick() }
        }

    private fun buildResizeHandle(): View {
        val handleSize = (22 * density).toInt()
        val handle = TextView(context).apply {
            text = "◢"
            textSize = 12f
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
        }
        val params = LayoutParams(handleSize, handleSize).apply {
            gravity = Gravity.BOTTOM or Gravity.END
        }
        handle.layoutParams = params
        handle.setOnTouchListener { _, event -> handleResize(event) }
        return handle
    }

    private fun handleDrag(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX; downRawY = event.rawY
                startX = layoutParams.x; startY = layoutParams.y
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && (abs(dx) > 10 || abs(dy) > 10)) dragging = true
                if (dragging) {
                    layoutParams.x = startX + dx.toInt()
                    layoutParams.y = startY + dy.toInt()
                    runCatching { windowManager.updateViewLayout(this, layoutParams) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    note = note.copy(x = layoutParams.x.toFloat(), y = layoutParams.y.toFloat())
                    onChanged(note)
                }
                dragging = false
            }
        }
        return true
    }

    private var resizeStartWidth = 0
    private var resizeStartHeight = 0

    private fun handleResize(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX; downRawY = event.rawY
                resizeStartWidth = layoutParams.width
                resizeStartHeight = layoutParams.height
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - downRawX).toInt()
                val dy = (event.rawY - downRawY).toInt()
                layoutParams.width = max((120 * density).toInt(), resizeStartWidth + dx)
                layoutParams.height = max((120 * density).toInt(), resizeStartHeight + dy)
                runCatching { windowManager.updateViewLayout(this, layoutParams) }
            }
            MotionEvent.ACTION_UP -> {
                note = note.copy(
                    widthDp = layoutParams.width / density,
                    heightDp = layoutParams.height / density
                )
                onChanged(note)
            }
        }
        return true
    }

    private fun togglePin() {
        note = note.copy(isPinned = !note.isPinned)
        onChanged(note)
    }

    private fun toggleMinimize() {
        minimized = !minimized
        note = note.copy(isMinimized = minimized)
        applyMinimizedState()
        onChanged(note)
    }

    private fun applyMinimizedState() {
        body.visibility = if (minimized) View.GONE else View.VISIBLE
        layoutParams.height = if (minimized) (36 * density).toInt() else (note.heightDp * density).toInt()
        runCatching { windowManager.updateViewLayout(this, layoutParams) }
    }

    private fun close() {
        onClosed(note)
    }

    private fun persist() {
        note = note.copy(strokes = drawingView.engine.currentStrokes())
        onChanged(note)
    }
}
