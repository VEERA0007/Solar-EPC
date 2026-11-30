package com.solarframe.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Brand colours that do not change with the theme. */
object Palette {
    val Sun = Color(0xFFFFB020)
    val SunDeep = Color(0xFFFF7A18)
    val Teal = Color(0xFF2DD4BF)
    val Sky = Color(0xFF60A5FA)
    val Good = Color(0xFF22C55E)
    val Warn = Color(0xFFF59E0B)
    val Bad = Color(0xFFF43F5E)
    val Ink = Color(0xFF0B1220)
    val sunGradient = Brush.linearGradient(listOf(Sun, SunDeep))
    val goodGradient = Brush.linearGradient(listOf(Color(0xFF16A34A), Color(0xFF2DD4BF)))
    val badGradient = Brush.linearGradient(listOf(Color(0xFFE11D48), Color(0xFFFF7A18)))
    val nightGradient = Brush.linearGradient(listOf(Color(0xFF1B2A4A), Color(0xFF0F1A33)))
}

private val DarkColors = darkColorScheme(
    primary = Palette.Sun, onPrimary = Palette.Ink,
    secondary = Palette.Teal, onSecondary = Palette.Ink,
    tertiary = Palette.Sky,
    background = Color(0xFF07101E), onBackground = Color(0xFFEAF0FF),
    surface = Color(0xFF0E1A2E), onSurface = Color(0xFFEAF0FF),
    surfaceVariant = Color(0xFF122238), onSurfaceVariant = Color(0xFF9FB6D8),
    surfaceContainerHigh = Color(0xFF1B3252),
    outline = Color(0xFF35527A), outlineVariant = Color(0xFF2A4163),
    error = Palette.Bad, onError = Color.White,
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFE08600), onPrimary = Color.White,
    secondary = Color(0xFF0E9F8E), onSecondary = Color.White,
    tertiary = Color(0xFF2563EB),
    background = Color(0xFFF3EFE4), onBackground = Color(0xFF0B1220),
    surface = Color.White, onSurface = Color(0xFF0B1220),
    surfaceVariant = Color(0xFFFFFFFF), onSurfaceVariant = Color(0xFF5B6B8C),
    surfaceContainerHigh = Color(0xFFEAEFF8),
    outline = Color(0xFFD5DDEC), outlineVariant = Color(0xFFE5EAF4),
    error = Color(0xFFE11D48), onError = Color.White,
)

private val Sans = FontFamily.SansSerif
private val Mono = FontFamily.Monospace

private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.4.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun SolarFrameTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
