package com.inklayer.app.presentation

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.inklayer.app.overlay.OverlayService
import com.inklayer.app.presentation.theme.InkLayerTheme
import com.inklayer.app.settings.AppTheme
import com.inklayer.app.settings.SettingsRepository
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember

class MainActivity : ComponentActivity() {

    private val overlayPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startDestination = when (intent.getStringExtra(EXTRA_DEEP_LINK)) {
            DEEP_LINK_VOCAB_ADD -> "vocabulary_add"
            else -> "home"
        }
        if (intent.getBooleanExtra(EXTRA_AUTOSTART, false) && hasOverlayPermission()) {
            startOverlayService()
        }
        setContent {
            val settings by remember { SettingsRepository(applicationContext) }.settings
                .collectAsState(initial = null)
            val current = settings ?: return@setContent
            InkLayerTheme(useDarkTheme = current.theme == AppTheme.DARK) {
                AppNavHost(
                    startDestination = startDestination,
                    hasOverlayPermission = { hasOverlayPermission() },
                    requestOverlayPermission = { requestOverlayPermission() },
                    startOverlay = { startOverlayService() },
                    stopOverlay = { startService(OverlayService.stopIntent(this)) }
                )
            }
        }
    }

    private fun hasOverlayPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)

    private fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        overlayPermissionLauncher.launch(intent)
    }

    private fun startOverlayService() {
        val intent = OverlayService.startIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }

    companion object {
        const val EXTRA_DEEP_LINK = "deep_link"
        /** Set by the Quick Settings tile when it could not start InkLayer from the shade. */
        const val EXTRA_AUTOSTART = "autostart"
        const val DEEP_LINK_VOCAB_ADD = "vocab_add"
    }
}
