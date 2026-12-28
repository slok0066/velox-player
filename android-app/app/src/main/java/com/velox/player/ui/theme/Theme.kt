package com.velox.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val VeloxBg = Color(0xFF0A0A0D)
val VeloxSurface = Color(0xFF14141A)
val VeloxSurfaceHigh = Color(0xFF1E1E27)
val VeloxBorder = Color(0xFF2B2B38)
val VeloxOrange = Color(0xFFFF6B2B)
val VeloxOrangeSoft = Color(0xFFFF9A62)
val VeloxTextPrimary = Color(0xFFF5F5F7)
val VeloxTextSecondary = Color(0xFF9A9AA8)
val VeloxGreen = Color(0xFF22C55E)
val VeloxRed = Color(0xFFEF4444)

private val VeloxColorScheme = darkColorScheme(
    primary = VeloxOrange,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF3A1F14),
    onPrimaryContainer = VeloxOrangeSoft,
    secondary = VeloxOrangeSoft,
    onSecondary = Color.Black,
    background = VeloxBg,
    onBackground = VeloxTextPrimary,
    surface = VeloxSurface,
    onSurface = VeloxTextPrimary,
    surfaceVariant = VeloxSurfaceHigh,
    onSurfaceVariant = VeloxTextSecondary,
    outline = VeloxBorder,
    error = VeloxRed
)

private val VeloxTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = VeloxTextPrimary),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = VeloxTextPrimary),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = VeloxTextPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, color = VeloxTextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, color = VeloxTextSecondary),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = VeloxTextSecondary)
)

@Composable
fun VeloxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VeloxColorScheme,
        typography = VeloxTypography,
        content = content
    )
}
