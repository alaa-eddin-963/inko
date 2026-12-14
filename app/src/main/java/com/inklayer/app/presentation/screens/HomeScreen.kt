package com.inklayer.app.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavHostController
import com.inklayer.app.R
import com.inklayer.app.overlay.OverlayService
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.inklayer.app.pen.PenInputService

@Composable
fun HomeScreen(
    navController: NavHostController,
    hasOverlayPermission: () -> Boolean,
    requestOverlayPermission: () -> Unit,
    startOverlay: () -> Unit,
    stopOverlay: () -> Unit
) {
    // Re-check the permission every time we come back from system Settings.
    var permissionGranted by remember { mutableStateOf(hasOverlayPermission()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionGranted = hasOverlayPermission()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val running by OverlayService.running.collectAsState()
    val fingerPassThrough by PenInputService.connected.collectAsState()
    val context = LocalContext.current

    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                // Header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painterResource(R.drawable.inklayer_logo),
                        contentDescription = null,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("InkLayer", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Write anywhere with your S Pen",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                }

                Spacer(Modifier.height(28.dp))
                StatusCard(
                    permissionGranted = permissionGranted,
                    running = running,
                    onGrant = requestOverlayPermission,
                    onStart = startOverlay,
                    onStop = stopOverlay
                )

                if (PenInputService.SUPPORTED) {
                    Spacer(Modifier.height(20.dp))
                    FingerTouchCard(enabled = fingerPassThrough, onOpenSettings = { PenInputService.openSettings(context) })
                }

                Spacer(Modifier.height(20.dp))
                HowToCard()

                Spacer(Modifier.height(28.dp))
                Text(
                    "Your stuff",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )
                NavRow(Icons.Filled.PhotoLibrary, "Saved annotations", "Screenshots you saved with ink") { navController.navigate("library") }
                NavRow(Icons.Filled.StickyNote2, "Sticky notes", "Floating handwritten notes") { navController.navigate("sticky") }
                NavRow(Icons.Filled.MenuBook, "Vocabulary", "Words you collected while reading") { navController.navigate("vocabulary") }
                NavRow(Icons.Filled.Notes, "Notes", "Saved text. Copy it back with one tap") { navController.navigate("notes") }
                NavRow(Icons.Filled.Settings, "Settings", "Pen defaults, toolbar, theme") { navController.navigate("settings") }
            }
        }
    }
}

@Composable
private fun StatusCard(
    permissionGranted: Boolean,
    running: Boolean,
    onGrant: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(20.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(10.dp).clip(CircleShape).background(
                        when {
                            !permissionGranted -> Color(0xFFFF9F1C)
                            running -> Color(0xFF2EC4B6)
                            else -> Color(0xFF8A8A99)
                        }
                    )
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    when {
                        !permissionGranted -> "Permission needed"
                        running -> "InkLayer is on"
                        else -> "InkLayer is off"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    !permissionGranted -> "Allow InkLayer to \"Display over other apps\" so it can show the pen bubble on top of other apps."
                    running -> "A pen bubble is floating on your screen. Open any app and tap the bubble to start writing."
                    else -> "Turn it on to get a floating pen bubble above every app."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(16.dp))
            when {
                !permissionGranted -> Button(onClick = onGrant, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Grant permission")
                }
                running -> OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.PowerSettingsNew, null, tint = Color(0xFFFF6B6B))
                    Spacer(Modifier.width(8.dp))
                    Text("Turn off", color = Color(0xFFFF6B6B))
                }
                else -> Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Filled.Layers, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Turn on InkLayer")
                }
            }
        }
    }
}

@Composable
private fun FingerTouchCard(enabled: Boolean, onOpenSettings: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(20.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.TouchApp, null, tint = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Finger touch while drawing", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    if (enabled) "On: in Draw mode the S Pen writes, and your finger still scrolls and taps the app."
                    else "Off: in Draw mode your finger is blocked. Turn on \"InkLayer finger touch while drawing\" in Accessibility settings (under Installed apps).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            Spacer(Modifier.width(12.dp))
            if (enabled) {
                Text("On", color = Color(0xFF2EC4B6), fontWeight = FontWeight.SemiBold)
            } else {
                Button(onClick = onOpenSettings) { Text("Turn on") }
            }
        }
    }
}

@Composable
private fun HowToCard() {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(20.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("How it works", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Step("1", "Tap the pen bubble to open the toolbar and start writing. It shrinks to the edge of the screen; tap its pen to see all tools.")
            Step("2", "Tap Draw ↔ Touch to switch between writing and letting the pen use the app. Your ink stays.")
            Step("3", "Hold the S Pen side button to erase quickly.")
            Step("4", "Select text in any app and tap \"Save to InkLayer\" to keep it as a word or a note.")
            Step("5", "Text you can't select, like pictures or scans? Tap Select text on the toolbar, then circle, underline or tap it with the pen.")
            Step("6", "Tap ✕ to hide the toolbar. Long-press the bubble, or use ⋯ → Turn off, to stop InkLayer.")
        }
    }
}

@Composable
private fun Step(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text(number, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
    ) {
        Row(
            Modifier.clickable(onClick = onClick).padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
        }
    }
}
