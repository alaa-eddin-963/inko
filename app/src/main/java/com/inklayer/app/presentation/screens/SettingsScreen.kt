package com.inklayer.app.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.inklayer.app.settings.AppTheme
import com.inklayer.app.settings.SettingsRepository
import com.inklayer.app.settings.ToolbarOrientation
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(navController: NavHostController) {
    val context = LocalContext.current
    val repository = remember(context) { SettingsRepository(context.applicationContext) }
    val settings by repository.settings.collectAsState(
        initial = com.inklayer.app.settings.AppSettings()
    )
    val scope = rememberCoroutineScope()

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Settings") },
            navigationIcon = {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text("Floating button position: (${settings.floatingButtonX}, ${settings.floatingButtonY})")

            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Vertical toolbar")
                Switch(
                    checked = settings.toolbarOrientation == ToolbarOrientation.VERTICAL,
                    onCheckedChange = { checked ->
                        scope.launch {
                            repository.setToolbarOrientation(
                                if (checked) ToolbarOrientation.VERTICAL else ToolbarOrientation.HORIZONTAL
                            )
                        }
                    }
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Light theme")
                Switch(
                    checked = settings.theme == AppTheme.LIGHT,
                    onCheckedChange = { checked ->
                        scope.launch {
                            repository.setTheme(if (checked) AppTheme.LIGHT else AppTheme.DARK)
                        }
                    }
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Start overlay on device boot")
                Switch(
                    checked = settings.startOverlayOnBoot,
                    onCheckedChange = { checked ->
                        scope.launch { repository.setStartOverlayOnBoot(checked) }
                    }
                )
            }

            Text(
                "Default pen color: #${settings.defaultPenColor.toString(16)}",
                modifier = Modifier.padding(top = 16.dp)
            )
            Text("Default pen thickness: ${settings.defaultPenWidth}px")
        }
    }
}
