package com.inklayer.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.inklayer.app.drawing.OverlayDrawingView
import kotlin.math.abs

/**
 * On tablets Android first offers a WRAP_CONTENT window only 580dp, and Compose silently cuts off
 * what doesn't fit. This reports "too small" so the window gets the width its content needs.
 */
private class FullWidthFrame(context: Context) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightMeasureSpec)
        val needed = measuredWidth
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (needed > measuredWidth) setMeasuredDimension(measuredWidth or MEASURED_STATE_TOO_SMALL, measuredHeight)
    }
}

/**
 * Owns the overlay windows (drawing surface, toolbar, floating bubble) and the switch between
 * modes.
 *
 * Window stacking matters: WindowManager stacks overlay windows in the order they are added, so
 * the full-screen drawing surface is created FIRST (hidden) and is never removed while the
 * service runs. Everything added afterwards (toolbar, bubble, sticky notes) sits above it, so the
 * S Pen can always reach the toolbar instead of drawing over it.
 */
class OverlayManager<T>(
    private val context: Context,
    private val owner: T,
    val toolbarState: ToolbarState,
    private val onToolbarAction: (ToolbarAction) -> Unit,
    private val onBubbleTap: () -> Unit,
    private val onBubbleLongPress: () -> Unit,
    private val onBubbleMoved: (x: Int, y: Int) -> Unit,
    /** Other windows the pen may land on (sticky notes), topmost first. */
    private val extraPenTargets: () -> Collection<View> = { emptyList() }
) where T : LifecycleOwner, T : SavedStateRegistryOwner {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val handler = Handler(Looper.getMainLooper())

    private val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    var drawingView: OverlayDrawingView? = null
        private set
    private var drawingParams: WindowManager.LayoutParams? = null

    private var toolbarView: View? = null
    private var toolbarParams: WindowManager.LayoutParams? = null

    private var panelView: ComposeView? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private var bubbleView: ComposeView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    val mode: OverlayMode get() = toolbarState.mode

    /**
     * True when [com.inklayer.app.pen.PenInputService] is capturing the S Pen. The ink layer can
     * then stay non-touchable even in Draw mode, so finger touches reach the app underneath.
     */
    var penCaptured: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (mode != OverlayMode.HIDDEN) setMode(mode)
        }

    /** Hides the toolbar and ink while the meaning card is open, so they don't lie on top of it. */
    var cardOpen: Boolean = false
        set(value) {
            field = value
            updateVisibility()
        }

    private fun updateVisibility() {
        val visibility = if (mode == OverlayMode.HIDDEN || cardOpen) View.GONE else View.VISIBLE
        toolbarView?.visibility = visibility
        drawingView?.visibility = visibility
    }

    /** Adds the (hidden) drawing surface. Call before any other overlay window is added. */
    fun prepareDrawingSurface(): OverlayDrawingView {
        drawingView?.let { return it }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            flagsFor(OverlayMode.HIDDEN),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = alphaFor(OverlayMode.HIDDEN)
        }
        val view = OverlayDrawingView(context).apply { visibility = View.GONE }
        windowManager.addView(view, params)
        drawingView = view
        drawingParams = params
        return view
    }

    @SuppressLint("ClickableViewAccessibility")
    fun showBubble(savedX: Int, savedY: Int) {
        if (bubbleView != null) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (savedX >= 0) savedX else (16 * density).toInt()
            y = savedY
        }
        val view = composeView { FloatingBubble(toolbarState.color) }
        view.setOnTouchListener(BubbleTouchHandler(view, params))
        view.visibility = if (mode == OverlayMode.HIDDEN) View.VISIBLE else View.GONE
        windowManager.addView(view, params)
        bubbleView = view
        bubbleParams = params
    }

    private fun ensureToolbar() {
        if (toolbarView != null) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = (32 * density).toInt()
        }
        val toolbar = composeView {
            FloatingToolbar(
                state = toolbarState,
                onAction = onToolbarAction,
                onDragHandle = { event -> dragWindow(event, toolbarView, params) }
            )
        }
        val view = FullWidthFrame(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(toolbar)
        }
        windowManager.addView(view, params)
        toolbarView = view
        toolbarParams = params
        addPanelWindow()
    }

    /** Separate window for the colour/size panel and the "more" menu (added above the toolbar). */
    @SuppressLint("ClickableViewAccessibility")
    private fun addPanelWindow() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = 0f
        }
        val view = composeView { ToolbarPanelContent(toolbarState, onToolbarAction) }
        view.visibility = View.GONE
        // Tap anywhere outside the panel (except on the toolbar itself) closes it.
        view.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE && !isOverToolbar(event.rawX, event.rawY)) {
                toolbarState.panel = ToolbarPanel.NONE
            }
            false
        }
        // Once the panel has measured itself, place it beside the toolbar and fade it in.
        view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (toolbarState.panel != ToolbarPanel.NONE && v.width > 0) positionPanel()
        }
        windowManager.addView(view, params)
        panelView = view
        panelParams = params

        owner.lifecycleScope.launch {
            snapshotFlow { toolbarState.panel }.collect { panel ->
                val pv = panelView ?: return@collect
                val pp = panelParams ?: return@collect
                if (panel == ToolbarPanel.NONE) {
                    pv.visibility = View.GONE
                    pp.alpha = 0f
                    runCatching { windowManager.updateViewLayout(pv, pp) }
                } else {
                    pv.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun isOverToolbar(x: Float, y: Float): Boolean {
        val tv = toolbarView ?: return false
        val loc = IntArray(2).also { tv.getLocationOnScreen(it) }
        return x >= loc[0] && x <= loc[0] + tv.width && y >= loc[1] && y <= loc[1] + tv.height
    }

    private fun positionPanel() {
        val tv = toolbarView ?: return
        val pv = panelView ?: return
        val pp = panelParams ?: return
        val loc = IntArray(2).also { tv.getLocationOnScreen(it) }
        val screenW = context.resources.displayMetrics.widthPixels
        val screenH = context.resources.displayMetrics.heightPixels
        val pw = pv.width
        val ph = pv.height
        val (x, y) = if (toolbarState.vertical) {
            val right = loc[0] + tv.width
            val x = if (right + pw <= screenW) right else loc[0] - pw
            x to loc[1]
        } else {
            val below = loc[1] + tv.height
            val y = if (below + ph <= screenH) below else loc[1] - ph
            (loc[0] + tv.width / 2 - pw / 2) to y
        }
        val nx = x.coerceIn(0, (screenW - pw).coerceAtLeast(0))
        val ny = y.coerceIn(0, (screenH - ph).coerceAtLeast(0))
        if (pp.x != nx || pp.y != ny || pp.alpha != 1f) {
            pp.x = nx
            pp.y = ny
            pp.alpha = 1f
            runCatching { windowManager.updateViewLayout(pv, pp) }
        }
    }

    fun setMode(newMode: OverlayMode) {
        toolbarState.mode = newMode
        val surface = prepareDrawingSurface()
        drawingParams?.let { params ->
            params.flags = flagsFor(newMode)
            params.alpha = alphaFor(newMode)
            runCatching { windowManager.updateViewLayout(surface, params) }
        }
        if (newMode == OverlayMode.HIDDEN) {
            toolbarState.panel = ToolbarPanel.NONE
            panelView?.visibility = View.GONE
            bubbleView?.visibility = View.VISIBLE
        } else {
            ensureToolbar()
            bubbleView?.visibility = View.GONE
        }
        updateVisibility()
    }

    /**
     * Android 12+ blocks touches that pass through another app's overlay unless that window is
     * at most 80% opaque, so the pass-through modes lower the surface's window alpha.
     */
    private fun alphaFor(mode: OverlayMode): Float = when (mode) {
        OverlayMode.WRITING -> if (penCaptured) PASS_THROUGH_ALPHA else 1f
        OverlayMode.BROWSE -> PASS_THROUGH_ALPHA
        OverlayMode.HIDDEN -> 0f
    }

    private fun flagsFor(mode: OverlayMode): Int = when (mode) {
        OverlayMode.WRITING -> if (penCaptured) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        else -> WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    }

    private fun composeView(content: @androidx.compose.runtime.Composable () -> Unit): ComposeView =
        ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent(content)
        }

    // ---- captured pen input ------------------------------------------------------------------

    private var penTarget: View? = null

    /** Routes one captured S Pen event (display coordinates) to the window under the pen. */
    fun routePenEvent(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> penTarget = findPenTarget(event.rawX, event.rawY)
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> Unit
            else -> return // hover etc.
        }
        val target = penTarget ?: return
        val loc = IntArray(2).also { target.getLocationOnScreen(it) }
        val copy = MotionEvent.obtain(event)
        copy.offsetLocation(event.rawX - event.x - loc[0], event.rawY - event.y - loc[1])
        target.dispatchTouchEvent(copy)
        copy.recycle()
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            penTarget = null
        }
    }

    private fun findPenTarget(x: Float, y: Float): View? {
        val candidates = buildList {
            panelView?.let { add(it) }
            toolbarView?.let { add(it) }
            addAll(extraPenTargets())
        }
        candidates.firstOrNull { it.isShown && it.width > 0 && it.contains(x, y) }?.let { return it }
        return drawingView
    }

    private fun View.contains(x: Float, y: Float): Boolean {
        val loc = IntArray(2).also { getLocationOnScreen(it) }
        return x >= loc[0] && x < loc[0] + width && y >= loc[1] && y < loc[1] + height
    }

    // ---- dragging ----------------------------------------------------------------------------

    private var dragDownX = 0f
    private var dragDownY = 0f
    private var dragStartX = 0
    private var dragStartY = 0
    private var dragging = false

    private fun dragWindow(event: MotionEvent, view: View?, params: WindowManager.LayoutParams): Boolean {
        view ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragDownX = event.rawX; dragDownY = event.rawY
                dragStartX = params.x; dragStartY = params.y
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - dragDownX
                val dy = event.rawY - dragDownY
                if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    dragging = true
                    toolbarState.panel = ToolbarPanel.NONE
                }
                if (dragging) {
                    params.x = dragStartX + dx.toInt()
                    params.y = dragStartY + dy.toInt()
                    runCatching { windowManager.updateViewLayout(view, params) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return true
    }

    /** Tap = open, drag = move, long-press = turn InkLayer off. */
    private inner class BubbleTouchHandler(
        private val view: View,
        private val params: WindowManager.LayoutParams
    ) : View.OnTouchListener {
        private var longPressed = false
        private val longPress = Runnable {
            if (!dragging) {
                longPressed = true
                view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                onBubbleLongPress()
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    longPressed = false
                    dragWindow(event, view, params)
                    handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong() + 300)
                }
                MotionEvent.ACTION_MOVE -> {
                    dragWindow(event, view, params)
                    if (dragging) handler.removeCallbacks(longPress)
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPress)
                    val wasDragging = dragging
                    dragWindow(event, view, params)
                    when {
                        longPressed -> Unit
                        wasDragging -> onBubbleMoved(params.x, params.y)
                        else -> onBubbleTap()
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPress)
                    dragWindow(event, view, params)
                }
            }
            return true
        }
    }

    private val visibilityBeforeCapture = mutableMapOf<View, Int>()

    /** Makes every InkLayer window invisible while a screenshot is taken, then restores them. */
    fun setHiddenForCapture(hide: Boolean) {
        val views = listOfNotNull(panelView, toolbarView, bubbleView, drawingView)
        if (hide) {
            views.forEach { v ->
                if (v !in visibilityBeforeCapture) visibilityBeforeCapture[v] = v.visibility
                v.visibility = View.INVISIBLE
            }
        } else {
            visibilityBeforeCapture.forEach { (v, vis) -> v.visibility = vis }
            visibilityBeforeCapture.clear()
        }
    }

    companion object {
        /** Android 12+ only lets touches pass through another app's overlay at <= 80% opacity. */
        private const val PASS_THROUGH_ALPHA = 0.8f
    }

    fun teardown() {
        handler.removeCallbacksAndMessages(null)
        listOf(panelView, toolbarView, bubbleView, drawingView).forEach { v ->
            v?.let { runCatching { windowManager.removeView(it) } }
        }
        toolbarView = null
        panelView = null
        panelParams = null
        bubbleView = null
        drawingView = null
        drawingParams = null
        toolbarParams = null
        bubbleParams = null
        toolbarState.mode = OverlayMode.HIDDEN
    }
}
