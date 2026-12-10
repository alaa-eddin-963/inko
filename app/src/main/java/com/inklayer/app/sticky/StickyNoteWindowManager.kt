package com.inklayer.app.sticky

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import com.inklayer.app.data.StickyNote
import com.inklayer.app.data.StickyNoteRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Creates, restores and tears down the independent floating sticky-note windows. */
class StickyNoteWindowManager(
    private val context: Context,
    private val repository: StickyNoteRepository
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val activeWindows = mutableMapOf<String, StickyNoteWindow>()

    private val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
    }

    fun restoreSavedNotes() {
        scope.launch {
            repository.getAllOnce().forEach { note -> addWindowFor(note) }
        }
    }

    fun createNoteAtCenter() {
        val metrics = context.resources.displayMetrics
        val note = repository.newNote(metrics.widthPixels / 3f, metrics.heightPixels / 3f)
        addWindowFor(note)
        scope.launch { repository.save(note) }
    }

    private fun addWindowFor(note: StickyNote) {
        if (activeWindows.containsKey(note.id)) return
        val density = context.resources.displayMetrics.density
        val params = WindowManager.LayoutParams(
            (note.widthDp * density).toInt(),
            (note.heightDp * density).toInt(),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = note.x.toInt()
            y = note.y.toInt()
        }
        val window = StickyNoteWindow(
            context, windowManager, note, params,
            onChanged = { updated -> scope.launch { repository.save(updated) } },
            onClosed = { closed -> removeWindow(closed) }
        )
        windowManager.addView(window, params)
        activeWindows[note.id] = window
    }

    private fun removeWindow(note: StickyNote) {
        activeWindows.remove(note.id)?.let { runCatching { windowManager.removeView(it) } }
        scope.launch { repository.delete(note) }
    }

    fun setHiddenForCapture(hide: Boolean) {
        activeWindows.values.forEach { it.visibility = if (hide) android.view.View.INVISIBLE else android.view.View.VISIBLE }
    }

    /** The open note windows, for routing pen input to them. */
    fun views(): Collection<android.view.View> = activeWindows.values

    fun teardown() {
        activeWindows.values.forEach { runCatching { windowManager.removeView(it) } }
        activeWindows.clear()
    }
}
