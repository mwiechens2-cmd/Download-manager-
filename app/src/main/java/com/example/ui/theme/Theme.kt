package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class DownloadXExtendedColors(
    val canvasBackground: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassBorder: Color,
    val glassBorderAccent: Color,
    val cyanAccent: Color,
    val blueAccent: Color,
    val botanicalEmerald: Color,
    val botanicalGlow: Color,
    val emeraldStatus: Color,
    val amberStatus: Color,
    val crimsonStatus: Color,
    val violetStream: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

val LocalDownloadXColors = staticCompositionLocalOf {
    DownloadXExtendedColors(
        canvasBackground = MidnightBlack,
        glassSurface = GlassSurface,
        glassSurfaceStrong = GlassSurfaceStrong,
        glassBorder = GlassBorderSubtle,
        glassBorderAccent = GlassBorderCyan,
        cyanAccent = LuminousCyan,
        blueAccent = ElectricBlue,
        botanicalEmerald = BotanicalEmerald,
        botanicalGlow = BotanicalForestGlow,
        emeraldStatus = EmeraldActive,
        amberStatus = AmberPaused,
        crimsonStatus = CrimsonAlert,
        violetStream = VioletStream,
        textPrimary = TextPrimary,
        textSecondary = TextSecondary,
        textMuted = TextMuted
    )
}

private val DownloadXDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0E2C66),
    onPrimaryContainer = Color(0xFFD8E6FF),
    secondary = LuminousCyan,
    onSecondary = Color(0xFF001F29),
    secondaryContainer = Color(0xFF0A3244),
    onSecondaryContainer = Color(0xFFB5F4FF),
    tertiary = BotanicalEmerald,
    onTertiary = Color(0xFF002110),
    background = MidnightBlack,
    onBackground = TextPrimary,
    surface = ObsidianCharcoal,
    onSurface = TextPrimary,
    surfaceVariant = SlateCharcoal,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = MidnightBlack,
    surfaceContainerLow = ObsidianCharcoal,
    surfaceContainer = SlateCharcoal,
    surfaceContainerHigh = ElevatedSlate,
    outline = GlassBorderSubtle,
    outlineVariant = Color(0x3310FF88),
    error = CrimsonAlert,
    onError = Color.White
)

private val DownloadXShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun DownloadXTheme(
    oledBlackMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val bg = if (oledBlackMode) TrueOledBlack else MidnightBlack
    val colorScheme = DownloadXDarkColorScheme.copy(
        background = bg,
        surfaceContainerLowest = bg
    )
    val extendedColors = DownloadXExtendedColors(
        canvasBackground = bg,
        glassSurface = if (oledBlackMode) Color(0xCC0A0F1A) else GlassSurface,
        glassSurfaceStrong = if (oledBlackMode) Color(0xEB0E1524) else GlassSurfaceStrong,
        glassBorder = GlassBorderSubtle,
        glassBorderAccent = GlassBorderCyan,
        cyanAccent = LuminousCyan,
        blueAccent = ElectricBlue,
        botanicalEmerald = BotanicalEmerald,
        botanicalGlow = BotanicalForestGlow,
        emeraldStatus = EmeraldActive,
        amberStatus = AmberPaused,
        crimsonStatus = CrimsonAlert,
        violetStream = VioletStream,
        textPrimary = TextPrimary,
        textSecondary = TextSecondary,
        textMuted = TextMuted
    )

    CompositionLocalProvider(LocalDownloadXColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DownloadXTypography,
            shapes = DownloadXShapes,
            content = content
        )
    }
}
