package com.r4remote.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val OnGreen = Color(0xFF2FBF71)
val WarnAmber = Color(0xFFE0A43A)
val BadRed = Color(0xFFE05A4F)
val Accent = Color(0xFF5B8DEF)

private val Dark = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    background = Color(0xFF0F1115),
    onBackground = Color(0xFFE8EAEF),
    surface = Color(0xFF181B22),
    onSurface = Color(0xFFE8EAEF),
    surfaceVariant = Color(0xFF262A33),
    onSurfaceVariant = Color(0xFF8A909C),
    outline = Color(0xFF2E333D),
    secondaryContainer = Color(0xFF262A33),
    onSecondaryContainer = Color(0xFFE8EAEF),
    error = BadRed,
)

private val Light = lightColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    background = Color(0xFFF4F5F7),
    onBackground = Color(0xFF15171C),
    surface = Color.White,
    onSurface = Color(0xFF15171C),
    surfaceVariant = Color(0xFFE3E5EA),
    onSurfaceVariant = Color(0xFF6B7180),
    outline = Color(0xFFD5D8DE),
    secondaryContainer = Color(0xFFE3E5EA),
    onSecondaryContainer = Color(0xFF15171C),
    error = BadRed,
)

@Composable
fun R4Theme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
