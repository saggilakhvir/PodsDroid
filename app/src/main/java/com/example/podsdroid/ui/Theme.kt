package com.example.podsdroid.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.podsdroid.NoiseMode
import com.example.podsdroid.ThemeMode

object PodsColors {
    val ElectricBlue = Color(0xFF0052FF)
    val ElectricBlueDark = Color(0xFF3B82F6)
    val Emerald = Color(0xFF34D399)
    val EmeraldDark = Color(0xFF059669)
    val Indigo = Color(0xFF0052FF)
    val IndigoSoft = Color(0xFF60A5FA)
    val Amber = Color(0xFFF59E0B)
    val Teal = Color(0xFF14B8A6)
    val Coral = Color(0xFFF87171)
    val CoralDark = Color(0xFFDC2626)
    val Slate = Color(0xFF94A3B8)
    val GlowLight = Color(0xFF8B80F9)
    val GlowDark = Color(0xFF3B82F6)
}

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4F8DFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1A2947),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF052E1E),
    secondaryContainer = Color(0xFF0F352A),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = Color(0xFF2DD4BF),
    background = Color(0xFF0B0D12),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF12151C),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1C212C),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF090B10),
    surfaceContainerLow = Color(0xFF10131A),
    surfaceContainer = Color(0xFF161A23),
    surfaceContainerHigh = Color(0xFF1E2431),
    surfaceContainerHighest = Color(0xFF272F40),
    outline = Color(0xFF2F374A),
    outlineVariant = Color(0xFF222836),
    error = Color(0xFFF87171),
    onError = Color(0xFF2B0A0A),
    errorContainer = Color(0xFF3B1519),
    onErrorContainer = Color(0xFFFECACA),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0052FF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6EEFF),
    onPrimaryContainer = Color(0xFF00329E),
    secondary = Color(0xFF059669),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFF0D9488),
    background = Color(0xFFF7F8FC),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFECEFF6),
    onSurfaceVariant = Color(0xFF64748B),
    surfaceContainerLowest = Color(0xFFF2F4F9),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F4FA),
    surfaceContainerHighest = Color(0xFFE3E8F2),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE8ECF4),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val PodsTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.SansSerif,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Monospace,
    ),
)

fun noiseModeAccent(mode: NoiseMode, darkTheme: Boolean): Color = when (mode) {
    NoiseMode.OFF -> if (darkTheme) Color(0xFF94A3B8) else Color(0xFF64748B)
    NoiseMode.ANC -> if (darkTheme) PodsColors.IndigoSoft else PodsColors.Indigo
    NoiseMode.TRANSPARENCY -> PodsColors.Amber
    NoiseMode.ADAPTIVE -> PodsColors.Teal
}

fun batteryColor(level: Int?, charging: Boolean, lowThreshold: Int, darkTheme: Boolean): Color {
    if (level == null) return if (darkTheme) Color(0xFF475569) else Color(0xFF94A3B8)
    if (charging) return if (darkTheme) PodsColors.Emerald else PodsColors.EmeraldDark
    if (level <= lowThreshold) return if (darkTheme) PodsColors.Coral else PodsColors.CoralDark
    if (level <= 40) return PodsColors.Amber
    return if (darkTheme) PodsColors.Emerald else PodsColors.EmeraldDark
}

@Composable
fun PodsDroidTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColorScheme else LightColorScheme,
        typography = PodsTypography,
        content = content,
    )
}
