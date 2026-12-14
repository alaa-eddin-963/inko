package com.inklayer.app.pen

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import com.inklayer.app.lens.ScreenTextReader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lets the S Pen draw while FINGER touches keep going to the app underneath.
 *
 * Android will not let a normal overlay window take stylus input but pass finger input through to
 * another app. Since Android 14 an accessibility service can ask for motion events from ONE input
 * source only ([AccessibilityServiceInfo.setMotionEventSources]). While InkLayer is in Draw mode
 * this service claims the stylus source: pen events come here (and are routed to the ink layer or
 * the toolbar by [handler]), while finger events never touch the filter and reach apps normally.
 * Outside Draw mode it claims nothing, so the pen works normally everywhere.
 *
 * It also gives the "Select text" tool access to the screen ([textReader]); the screen is read only
 * at the moment the user marks something with that tool.
 */
class PenInputService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _connected.value = true
        applyIntercept()
    }

    override fun onMotionEvent(event: MotionEvent) {
        val h = handler
        if (h == null) {
            // Overlay is gone: never keep the pen captured.
            setIntercepting(false)
            return
        }
        h(event)
    }

    /** Tracks which app is in front, so each app can keep its own ink. Only the package is used. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: return
        if (pkg == packageName) return
        // Only real activities count as "switching app" (not dialogs, keyboards, toasts, panels).
        val isActivity = runCatching {
            packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
        }.isSuccess
        if (isActivity) _foregroundApp.value = pkg
    }
    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        if (instance === this) instance = null
        _connected.value = false
    }

    private fun applyIntercept() = setIntercepting(wantIntercept && handler != null)

    private fun setIntercepting(on: Boolean) {
        if (!SUPPORTED) return
        val info = serviceInfo ?: return
        val sources = if (on) InputDevice.SOURCE_STYLUS else 0
        if (info.motionEventSources == sources) return
        info.motionEventSources = sources
        serviceInfo = info
    }

    companion object {
        /** setMotionEventSources needs Android 14 (API 34). */
        val SUPPORTED = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

        private var instance: PenInputService? = null
        private var wantIntercept = false

        private val _foregroundApp = MutableStateFlow<String?>(null)
        /** Package of the app currently in front (null until the first app switch is seen). */
        val foregroundApp: StateFlow<String?> = _foregroundApp.asStateFlow()

        private val _connected = MutableStateFlow(false)
        /** True while the user has this service switched on in Accessibility settings. */
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        /** Receives every captured pen event (display coordinates). Set by the overlay service. */
        var handler: ((MotionEvent) -> Unit)? = null

        /** True when pen events are actually being captured right now. */
        val isActive: Boolean get() = SUPPORTED && instance != null

        fun requestIntercept(on: Boolean) {
            wantIntercept = on
            instance?.applyIntercept()
        }

        /** Reads marked text off the screen; null while the service is switched off. */
        fun textReader(): ScreenTextReader? = instance?.let { ScreenTextReader(it) }

        fun openSettings(context: Context) {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
