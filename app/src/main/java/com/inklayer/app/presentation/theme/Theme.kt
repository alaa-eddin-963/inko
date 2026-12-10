package com.inklayer.app.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val InkViolet = Color(0xFF3A86FF) // brand blue, from the app icon
val InkCharcoal = Color(0xFF121319)
val InkCharcoalLight = Color(0xFF1C1E27)
val InkWhite = Color(0xFFF5F5FA)

private val DarkColors = darkColorScheme(
    primary = InkViolet,
    onPrimary = InkWhite,
    background = InkCharcoal,
    onBackground = InkWhite,
    surface = InkCharcoalLight,
    onSurface = InkWhite,
    secondary = InkViolet,
    // Buttons like the floating "Add" button and selected chips use container colours; without
    // these Material falls back to its default purple.
    primaryContainer = Color(0xFF1E4A9A),
    onPrimaryContainer = InkWhite,
    secondaryContainer = Color(0xFF1C3666),
    onSecondaryContainer = InkWhite,
    surfaceVariant = Color(0xFF252833),
    onSurfaceVariant = Color(0xFFB9BCC8)
)

private val LightColors = lightColorScheme(
    primary = InkViolet,
    onPrimary = Color.White,
    background = Color(0xFFF7F7FB),
    onBackground = Color(0xFF121319),
    surface = Color.White,
    onSurface = Color(0xFF121319),
    secondary = InkViolet,
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF0B2A66),
    secondaryContainer = Color(0xFFDCE6FA),
    onSecondaryContainer = Color(0xFF0B2A66)
)

@Composable
fun InkLayerTheme(useDarkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (useDarkTheme) DarkColors else LightColors,
        content = content
    )
}
