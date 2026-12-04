package com.autopulse.obd.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = PulseBlue,
    secondary = PulseAmber,
    error = DangerRed,
    background = SurfaceDark,
    surface = SurfaceDark,
    onPrimary = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary = PulseBlueDark,
    secondary = PulseAmber,
    error = DangerRed,
    background = SurfaceLight,
    surface = SurfaceLight,
    onPrimary = Color.White,
)

@Composable
fun AutoPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content,
    )
}
