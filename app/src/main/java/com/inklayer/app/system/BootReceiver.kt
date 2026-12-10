package com.inklayer.app.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.inklayer.app.overlay.OverlayService
import com.inklayer.app.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Starts InkLayer after the device boots, if "Start on boot" is on in Settings. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val enabled = SettingsRepository(app).settings.first().startOverlayOnBoot
                if (enabled && Settings.canDrawOverlays(app)) {
                    runCatching { app.startForegroundService(OverlayService.startIntent(app)) }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
