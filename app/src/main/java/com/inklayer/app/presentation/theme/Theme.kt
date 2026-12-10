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
    secondary = InkViolet
)

private val LightColors = lightColorScheme(
    primary = InkViolet,
    onPrimary = Color.White,
    background = Color(0xFFF7F7FB),
    onBackground = Color(0xFF121319),
    surface = Color.White,
    onSurface = Color(0xFF121319),
    secondary = InkViolet
)

@Composable
fun InkLayerTheme(useDarkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (useDarkTheme) DarkColors else LightColors,
        content = content
    )
}
