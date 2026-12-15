package com.nh4.translator.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val IndigoPrimary = Color(0xFF6C50D9)
val BlueAccent = Color(0xFF2B6BE0)
val TealPartner = Color(0xFF0E7C7B)

private val LightColors = lightColorScheme(
    primary = IndigoPrimary,
    secondary = BlueAccent,
    tertiary = TealPartner,
    background = Color(0xFFF3F4F9),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE7E9F4),
    onPrimary = Color.White,
    onBackground = Color(0xFF161826),
    onSurface = Color(0xFF161826),
    error = Color(0xFFC93B3B)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8B73FF),
    secondary = Color(0xFF5A97FF),
    tertiary = Color(0xFF2CC5C3),
    background = Color(0xFF0E1019),
    surface = Color(0xFF171A27),
    surfaceVariant = Color(0xFF222638),
    onPrimary = Color.White,
    onBackground = Color(0xFFECEEF8),
    onSurface = Color(0xFFECEEF8),
    error = Color(0xFFFF6B6B)
)

@Composable
fun TraducteurNH4Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
