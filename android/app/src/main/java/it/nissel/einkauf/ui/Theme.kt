package it.nissel.einkauf.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.glance.material3.ColorProviders

// Das Lila der Web-App (#B197FC) mit Abstufungen, die auf hellem und dunklem Grund lesbar sind.
private val light = lightColorScheme(
    primary = Color(0xFF5F3DC4),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB197FC),
    onPrimaryContainer = Color(0xFF21005D),
    secondaryContainer = Color(0xFFE9E1FF),
    onSecondaryContainer = Color(0xFF2B1A57),
    background = Color(0xFFFBF9FF),
    surface = Color(0xFFFBF9FF),
    surfaceVariant = Color(0xFFEAE5F3),
    surfaceContainer = Color(0xFFF1EDF9),
    error = Color(0xFFB00020),
)

private val dark = darkColorScheme(
    primary = Color(0xFFC5B1FF),
    onPrimary = Color(0xFF2F1470),
    primaryContainer = Color(0xFF4A3192),
    onPrimaryContainer = Color(0xFFE9DEFF),
    secondaryContainer = Color(0xFF3B2F5C),
    onSecondaryContainer = Color(0xFFE9DEFF),
    background = Color(0xFF141218),
    surface = Color(0xFF141218),
)

val glanceColors = ColorProviders(light = light, dark = dark)

@Composable
fun EinkaufTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
}
