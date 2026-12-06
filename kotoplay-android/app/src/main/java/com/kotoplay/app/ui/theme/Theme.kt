package com.kotoplay.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object KotoColors {
    val InkBg = Color(0xFF0B0D12)
    val InkSurface = Color(0xFF13161E)
    val InkCard = Color(0xFF1A1F2B)
    val InkElevated = Color(0xFF222836)
    val InkBorder = Color(0xFF2B3242)

    val TextPrimary = Color(0xFFF2F4F8)
    val TextSecondary = Color(0xFF9BA3B4)
    val TextMuted = Color(0xFF6B7385)

    val Vermilion = Color(0xFFE8544E)      // Shu-iro 朱色 - acento principal
    val VermilionDim = Color(0xFF3A1D1F)
    val Amber = Color(0xFFF0B44C)          // Kitsune Gold - favoritos & freq
    val AmberDim = Color(0xFF332917)
    val Matcha = Color(0xFF3CC6A0)         // Heiban / offline ok
    val MatchaDim = Color(0xFF143129)
    val Indigo = Color(0xFF7B96FF)         // Tags gramaticais & desconjugação
    val IndigoDim = Color(0xFF1E2642)
}

private val KotoDarkColorScheme = darkColorScheme(
    primary = KotoColors.Vermilion,
    onPrimary = Color.White,
    primaryContainer = KotoColors.VermilionDim,
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = KotoColors.Amber,
    onSecondary = Color(0xFF1A1300),
    secondaryContainer = KotoColors.AmberDim,
    onSecondaryContainer = Color(0xFFFFE5B5),
    tertiary = KotoColors.Matcha,
    onTertiary = Color(0xFF002117),
    background = KotoColors.InkBg,
    onBackground = KotoColors.TextPrimary,
    surface = KotoColors.InkSurface,
    onSurface = KotoColors.TextPrimary,
    surfaceVariant = KotoColors.InkCard,
    onSurfaceVariant = KotoColors.TextSecondary,
    outline = KotoColors.InkBorder,
    outlineVariant = Color(0xFF1F2430),
    error = Color(0xFFFF6B6B)
)

private val KotoTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun KotoPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KotoDarkColorScheme,
        typography = KotoTypography,
        content = content
    )
}
