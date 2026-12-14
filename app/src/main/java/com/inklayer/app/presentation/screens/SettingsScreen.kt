package com.inklayer.app.presentation.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.inklayer.app.R
import com.inklayer.app.overlay.ToolbarState
import com.inklayer.app.pen.PenInputService
import com.inklayer.app.settings.AppSettings
import com.inklayer.app.settings.AppTheme
import com.inklayer.app.settings.SettingsRepository
import com.inklayer.app.settings.ToolbarOrientation
import com.inklayer.app.system.OverlayTileService
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(navController: NavHostController) {
    val context = LocalContext.current
    val repository = remember(context) { SettingsRepository(context.applicationContext) }
    val settings by repository.settings.collectAsState(initial = AppSettings())
    val fingerTouchOn by PenInputService.connected.collectAsState()
    val scope = rememberCoroutineScope()

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Settings") },
            navigationIcon = {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {

                Section("Pen") {
                    Label("Colour")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ToolbarState.PALETTE.forEach { c ->
                            val selected = c == settings.defaultPenColor
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(1.dp, Color(0x55888888), CircleShape)
                                    .clickable { scope.launch { repository.setDefaultPenColor(c) } }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Label("Size")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        ToolbarState.WIDTHS.forEachIndexed { i, w ->
                            val selected = w == settings.defaultPenWidth
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                    )
                                    .clickable { scope.launch { repository.setDefaultPenWidth(w) } },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier.size((6 + i * 5).dp).clip(CircleShape).background(
                                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        }
                    }
                }

                Section("Toolbar & bubble") {
                    SwitchRow(
                        "Small toolbar",
                        "Shrinks to the edge of the screen when you don't use it, and hides during full-screen videos.",
                        settings.smallToolbar
                    ) { on -> scope.launch { repository.setSmallToolbar(on) } }
                    SwitchRow(
                        "Vertical toolbar",
                        "Stack the tools in a column instead of a row.",
                        settings.toolbarOrientation == ToolbarOrientation.VERTICAL
                    ) { on ->
                        scope.launch {
                            repository.setToolbarOrientation(if (on) ToolbarOrientation.VERTICAL else ToolbarOrientation.HORIZONTAL)
                        }
                    }
                    ActionRow("Reset bubble position", "Moves the pen bubble back to the top-left the next time InkLayer starts.", "Reset") {
                        scope.launch { repository.resetFloatingButtonPosition() }
                        Toast.makeText(context, "Bubble position reset", Toast.LENGTH_SHORT).show()
                    }
                }

                if (PenInputService.SUPPORTED) {
                    Section("Finger touch & apps") {
                        if (fingerTouchOn) {
                            Text(
                                "Finger touch while drawing is on.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF2EC4B6)
                            )
                        } else {
                            ActionRow(
                                "Finger touch while drawing",
                                "Off. Turn on \"InkLayer finger touch while drawing\" in Accessibility settings.",
                                "Open"
                            ) { PenInputService.openSettings(context) }
                        }
                        SwitchRow(
                            "Separate ink for each app",
                            if (fingerTouchOn) "Each app keeps its own ink. It comes back when you return to that app."
                            else "Needs finger touch (above) to be on.",
                            settings.separateInkPerApp,
                            enabled = fingerTouchOn
                        ) { on -> scope.launch { repository.setSeparateInkPerApp(on) } }
                    }
                }

                Section("General") {
                    SwitchRow("Light theme", "Use a light look for this app.", settings.theme == AppTheme.LIGHT) { on ->
                        scope.launch { repository.setTheme(if (on) AppTheme.LIGHT else AppTheme.DARK) }
                    }
                    SwitchRow("Start on boot", "Turn InkLayer on automatically after the tablet restarts.", settings.startOverlayOnBoot) { on ->
                        scope.launch { repository.setStartOverlayOnBoot(on) }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ActionRow("Quick Settings tile", "Turn InkLayer on or off from the notification shade.", "Add") {
                            requestAddTile(context)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun requestAddTile(context: android.content.Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val manager = context.getSystemService(StatusBarManager::class.java) ?: return
    manager.requestAddTileService(
        ComponentName(context, OverlayTileService::class.java),
        context.getString(R.string.app_name),
        Icon.createWithResource(context, R.drawable.ic_notification),
        context.mainExecutor
    ) { result ->
        val message = when (result) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Tile added to Quick Settings"
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "The tile is already in Quick Settings"
            else -> null
        }
        message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(20.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked && enabled, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        Spacer(Modifier.width(12.dp))
        OutlinedButton(onClick = onClick) { Text(action) }
    }
}
