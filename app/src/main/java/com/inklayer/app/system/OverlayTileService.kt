package com.inklayer.app.system

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.inklayer.app.R
import com.inklayer.app.overlay.OverlayService
import com.inklayer.app.presentation.MainActivity

/** Quick Settings tile: turns InkLayer on or off from the notification shade. */
class OverlayTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (OverlayService.running.value) {
            startService(OverlayService.stopIntent(this))
            qsTile?.state = Tile.STATE_INACTIVE
            qsTile?.updateTile()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            openApp(autostart = false)
            return
        }
        // Starting a foreground service from the shade can be refused on newer Android; if so,
        // open the app, which turns InkLayer on from the foreground.
        val started = runCatching { startForegroundService(OverlayService.startIntent(this)) }.isSuccess
        if (started) {
            qsTile?.state = Tile.STATE_ACTIVE
            qsTile?.updateTile()
        } else {
            openApp(autostart = true)
        }
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        tile.state = if (OverlayService.running.value) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_notification)
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp(autostart: Boolean) {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(MainActivity.EXTRA_AUTOSTART, autostart)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
