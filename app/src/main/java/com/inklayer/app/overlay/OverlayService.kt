package com.inklayer.app.overlay

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import com.inklayer.app.InkLayerApp
import com.inklayer.app.R
import com.inklayer.app.capture.CaptureConsentActivity
import com.inklayer.app.capture.CaptureSignals
import com.inklayer.app.capture.QuickSaveActivity
import com.inklayer.app.core.DrawingTool
import com.inklayer.app.core.InkPoint
import com.inklayer.app.core.StrokeSerializer
import com.inklayer.app.data.StickyNoteRepository
import com.inklayer.app.lens.ScreenTextReader
import com.inklayer.app.pen.PenInputService
import com.inklayer.app.presentation.MainActivity
import com.inklayer.app.settings.SettingsRepository
import com.inklayer.app.settings.ToolbarOrientation
import com.inklayer.app.sticky.StickyNoteWindowManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the floating bubble, toolbar and drawing surface alive while the
 * user is inside another application. Implements [SavedStateRegistryOwner] so Compose can run in
 * its overlay windows.
 */
class OverlayService : LifecycleService(), SavedStateRegistryOwner {

    private val savedStateController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    private lateinit var overlayManager: OverlayManager<OverlayService>
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var stickyNoteWindowManager: StickyNoteWindowManager
    private val toolbarState = ToolbarState()
    private var initialized = false

    override fun onCreate() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        stickyNoteWindowManager = StickyNoteWindowManager(
            applicationContext,
            StickyNoteRepository((application as InkLayerApp).database.stickyNoteDao())
        )
        overlayManager = OverlayManager(
            context = this,
            owner = this,
            toolbarState = toolbarState,
            onToolbarAction = ::handleToolbarAction,
            onBubbleTap = { setMode(OverlayMode.WRITING) },
            onBubbleLongPress = {
                Toast.makeText(this, "InkLayer turned off", Toast.LENGTH_SHORT).show()
                stopOverlay()
            },
            onBubbleMoved = { x, y -> lifecycleScope.launch { settingsRepository.setFloatingButtonPosition(x, y) } },
            onToolbarMoved = { onRight, height ->
                lifecycleScope.launch { settingsRepository.setToolbarPlace(onRight, height) }
            },
            extraPenTargets = { stickyNoteWindowManager.views() }
        )
        PenInputService.handler = { overlayManager.routePenEvent(it) }
        // Turning the accessibility service on/off takes effect immediately, even mid-session.
        lifecycleScope.launch {
            PenInputService.connected.collect { updatePenCapture() }
        }
        lifecycleScope.launch {
            settingsRepository.settings.collect { s ->
                separateInkPerApp = s.separateInkPerApp
                toolbarState.vertical = s.toolbarOrientation == ToolbarOrientation.VERTICAL
                overlayManager.compact = s.smallToolbar
                overlayManager.setToolbarPlace(s.toolbarOnRight, s.toolbarHeight)
            }
        }
        lifecycleScope.launch {
            PenInputService.foregroundApp.collect { pkg -> if (pkg != null) switchInkToApp(pkg) }
        }
        lifecycleScope.launch {
            CaptureSignals.hideOverlays.collect { hide ->
                overlayManager.setHiddenForCapture(hide)
                stickyNoteWindowManager.setHiddenForCapture(hide)
            }
        }
        lifecycleScope.launch {
            CaptureSignals.cardOpen.collect { overlayManager.cardOpen = it }
        }
        _running.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        startForeground(NOTIFICATION_ID, buildNotification())

        if (intent?.action == ACTION_STOP) {
            stopOverlay()
            return START_NOT_STICKY
        }

        if (!initialized) {
            initialized = true
            // Drawing surface first, so every later window (toolbar, bubble, notes) stacks above it.
            overlayManager.prepareDrawingSurface().apply {
                onChanged = ::refreshHistory
                onTextMarked = ::openMarkedText
            }
            stickyNoteWindowManager.restoreSavedNotes()
            lifecycleScope.launch {
                val settings = settingsRepository.settings.first()
                toolbarState.color = settings.defaultPenColor
                toolbarState.widthIndex = ToolbarState.WIDTHS.indexOfFirst { it == settings.defaultPenWidth }
                    .let { if (it < 0) 1 else it }
                toolbarState.vertical = settings.toolbarOrientation == ToolbarOrientation.VERTICAL
                applyPenToView()
                overlayManager.showBubble(settings.floatingButtonX, settings.floatingButtonY)
            }
        }

        if (intent?.action == ACTION_CREATE_NOTE) {
            stickyNoteWindowManager.createNoteAtCenter()
        }
        return START_STICKY
    }

    // ---- separate ink per app ----------------------------------------------------------------

    private var separateInkPerApp = true
    private var currentApp: String? = null
    private val inkByApp = mutableMapOf<String, List<com.inklayer.app.core.InkStroke>>()

    /** Puts away the current app's ink and brings back the ink last drawn over [pkg]. */
    private fun switchInkToApp(pkg: String) {
        val view = overlayManager.drawingView ?: return
        val previous = currentApp
        currentApp = pkg
        if (!separateInkPerApp || previous == null || previous == pkg) return
        val strokes = view.engine.currentStrokes()
        if (strokes.isEmpty()) inkByApp.remove(previous) else inkByApp[previous] = strokes
        view.loadStrokes(inkByApp[pkg] ?: emptyList())
        refreshHistory()
    }

    private fun setMode(mode: OverlayMode) {
        overlayManager.setMode(mode)
        updatePenCapture()
        applyPenToView()
        refreshHistory()
    }

    /** Capture the S Pen only in Draw mode, and only if the accessibility service is on. */
    private fun updatePenCapture() {
        val capture = overlayManager.mode == OverlayMode.WRITING
        PenInputService.requestIntercept(capture)
        overlayManager.penCaptured = capture && PenInputService.isActive
    }

    private fun applyPenToView() {
        overlayManager.drawingView?.apply {
            currentTool = toolbarState.tool
            currentColor = toolbarState.color
            currentWidth = toolbarState.width
            eraserMode = toolbarState.eraserMode
        }
    }

    private fun refreshHistory() {
        val engine = overlayManager.drawingView?.engine
        toolbarState.canUndo = engine?.canUndo() == true
        toolbarState.canRedo = engine?.canRedo() == true
    }

    private fun handleToolbarAction(action: ToolbarAction) {
        val view = overlayManager.drawingView
        when (action) {
            is ToolbarAction.SelectTool -> {
                if (action.tool == DrawingTool.TEXT_SELECT && !startTextSelect()) return
                toolbarState.tool = action.tool
                applyPenToView()
                // Picking a tool means "I want to write now".
                if (overlayManager.mode != OverlayMode.WRITING) setMode(OverlayMode.WRITING)
            }
            is ToolbarAction.SelectColor -> {
                toolbarState.color = action.color
                if (toolbarState.tool in NON_INK_TOOLS) toolbarState.tool = DrawingTool.PEN
                applyPenToView()
                if (overlayManager.mode != OverlayMode.WRITING) setMode(OverlayMode.WRITING)
                lifecycleScope.launch { settingsRepository.setDefaultPenColor(action.color) }
            }
            is ToolbarAction.SelectEraserMode -> {
                toolbarState.eraserMode = action.mode
                toolbarState.panel = ToolbarPanel.NONE
                applyPenToView()
            }
            is ToolbarAction.SelectWidth -> {
                toolbarState.widthIndex = action.index
                applyPenToView()
                lifecycleScope.launch { settingsRepository.setDefaultPenWidth(toolbarState.width) }
            }
            ToolbarAction.Undo -> view?.undo()
            ToolbarAction.Redo -> view?.redo()
            ToolbarAction.ToggleMode -> {
                toolbarState.panel = ToolbarPanel.NONE
                setMode(if (overlayManager.mode == OverlayMode.WRITING) OverlayMode.BROWSE else OverlayMode.WRITING)
            }
            ToolbarAction.Expand -> overlayManager.expandToolbar()
            ToolbarAction.Wake -> overlayManager.showPill()
            ToolbarAction.Close -> setMode(OverlayMode.HIDDEN)
            ToolbarAction.StickyNote -> {
                toolbarState.panel = ToolbarPanel.NONE
                stickyNoteWindowManager.createNoteAtCenter()
            }
            ToolbarAction.Save -> {
                toolbarState.panel = ToolbarPanel.NONE
                requestScreenshotSave()
            }
            ToolbarAction.Vocabulary -> {
                toolbarState.panel = ToolbarPanel.NONE
                setMode(OverlayMode.BROWSE)
                openVocabularyQuickAdd()
            }
            ToolbarAction.SaveClipboard -> {
                toolbarState.panel = ToolbarPanel.NONE
                // Let the pen and keyboard reach the sheet instead of the ink layer.
                setMode(OverlayMode.BROWSE)
                startActivity(
                    Intent(this, QuickSaveActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(QuickSaveActivity.EXTRA_FROM_CLIPBOARD, true)
                )
            }
            ToolbarAction.ClearAll -> {
                toolbarState.panel = ToolbarPanel.NONE
                view?.clearAll()
            }
            ToolbarAction.TurnOff -> stopOverlay()
        }
    }

    // ---- select text -------------------------------------------------------------------------

    private var toolBeforeTextSelect = DrawingTool.PEN
    private var readingText: Job? = null

    /** False when the screen can't be read because the accessibility service is off. */
    private fun startTextSelect(): Boolean {
        if (PenInputService.textReader() == null) {
            Toast.makeText(this, "To select text, turn on \"InkLayer finger touch while drawing\" here.", Toast.LENGTH_LONG).show()
            setMode(OverlayMode.BROWSE)
            PenInputService.openSettings(this)
            return false
        }
        if (toolbarState.tool != DrawingTool.TEXT_SELECT) toolBeforeTextSelect = toolbarState.tool
        Toast.makeText(this, "Circle, underline or tap text with the pen", Toast.LENGTH_SHORT).show()
        return true
    }

    /** Opens the marked text in the meaning card, then goes back to the tool used before. */
    private fun openMarkedText(mark: List<InkPoint>) {
        val reader = PenInputService.textReader() ?: return
        if (readingText?.isActive == true) return
        readingText = lifecycleScope.launch {
            val message = when (val result = reader.read(mark)) {
                is ScreenTextReader.Result.Found -> {
                    toolbarState.tool = toolBeforeTextSelect
                    setMode(OverlayMode.BROWSE)
                    startActivity(
                        Intent(this@OverlayService, QuickSaveActivity::class.java)
                            .setAction(Intent.ACTION_PROCESS_TEXT)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                            .putExtra(Intent.EXTRA_PROCESS_TEXT, result.text)
                    )
                    return@launch
                }
                ScreenTextReader.Result.Nothing -> "No text found there. Try circling it again."
                ScreenTextReader.Result.Protected -> "This app doesn't allow its screen to be read."
                ScreenTextReader.Result.NoAccess ->
                    "Turn InkLayer off and on again in Accessibility settings to allow text selection."
            }
            Toast.makeText(this@OverlayService, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun requestScreenshotSave() {
        val strokes = overlayManager.drawingView?.engine?.currentStrokes() ?: emptyList()
        val intent = Intent(this, CaptureConsentActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(CaptureConsentActivity.EXTRA_STROKES_JSON, StrokeSerializer.toJson(strokes))
            val loc = IntArray(2)
            overlayManager.drawingView?.getLocationOnScreen(loc)
            putExtra(CaptureConsentActivity.EXTRA_OFFSET_X, loc[0])
            putExtra(CaptureConsentActivity.EXTRA_OFFSET_Y, loc[1])
        }
        startActivity(intent)
    }

    private fun openVocabularyQuickAdd() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(MainActivity.EXTRA_DEEP_LINK, MainActivity.DEEP_LINK_VOCAB_ADD)
        }
        startActivity(intent)
    }

    private fun stopOverlay() {
        releasePen()
        overlayManager.teardown()
        stickyNoteWindowManager.teardown()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releasePen() {
        PenInputService.requestIntercept(false)
        PenInputService.handler = null
    }

    override fun onDestroy() {
        releasePen()
        overlayManager.teardown()
        stickyNoteWindowManager.teardown()
        _running.value = false
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The drawing surface is MATCH_PARENT, so WindowManager re-measures it on rotation.
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, OverlayService::class.java).apply { action = ACTION_STOP }
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openPendingIntent = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, InkLayerApp.CHANNEL_OVERLAY)
            .setContentTitle(getString(R.string.notif_overlay_title))
            .setContentText(getString(R.string.notif_overlay_text))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .addAction(0, "Turn off", stopPendingIntent)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        private val NON_INK_TOOLS = setOf(DrawingTool.ERASER, DrawingTool.LASSO, DrawingTool.TEXT_SELECT)
        const val ACTION_STOP = "com.inklayer.app.action.STOP_OVERLAY"
        const val ACTION_CREATE_NOTE = "com.inklayer.app.action.CREATE_NOTE"

        private val _running = MutableStateFlow(false)
        /** True while the overlay service is alive; observed by the Home screen. */
        val running: StateFlow<Boolean> = _running.asStateFlow()

        fun startIntent(context: Context): Intent = Intent(context, OverlayService::class.java)
        fun stopIntent(context: Context): Intent =
            Intent(context, OverlayService::class.java).apply { action = ACTION_STOP }
    }
}
