package com.aliazizdbab.cycleopstimer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aliazizdbab.cycleopstimer.model.PhaseColorTag

object IndustrialColors {
    val Background = Color(0xFF0B0E11)
    val Surface = Color(0xFF131820)
    val SurfaceElevated = Color(0xFF1B232E)
    val SurfaceCard = Color(0xFF161D26)
    val Border = Color(0xFF283445)
    val BorderStrong = Color(0xFF3A4B63)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
    val Danger = Color(0xFFEF4444)
    val Warning = Color(0xFFF59E0B)
    val Success = Color(0xFF22C55E)
}

fun PhaseColorTag.toColor(): Color = Color(this.argbHex)
fun PhaseColorTag.toSurfaceTint(): Color = Color(this.surfaceTintHex)

private val IndustrialTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 60.sp,
        lineHeight = 64.sp,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        letterSpacing = 0.4.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun CycleOpsTheme(
    accentColor: Color = IndustrialColors.Success,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = accentColor,
        onPrimary = Color(0xFF06100A),
        secondary = IndustrialColors.Warning,
        onSecondary = Color(0xFF140D02),
        background = IndustrialColors.Background,
        onBackground = IndustrialColors.TextPrimary,
        surface = IndustrialColors.Surface,
        onSurface = IndustrialColors.TextPrimary,
        surfaceVariant = IndustrialColors.SurfaceElevated,
        onSurfaceVariant = IndustrialColors.TextSecondary,
        outline = IndustrialColors.Border,
        outlineVariant = IndustrialColors.BorderStrong,
        error = IndustrialColors.Danger,
        onError = Color.White
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = IndustrialTypography,
        content = content
    )
}
