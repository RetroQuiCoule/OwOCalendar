package com.owocalendar.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DarkBg = Color(0xFF0D1117)
val DarkSurface = Color(0xFF161C24)
val DarkSurfaceElevated = Color(0xFF1F2733)
val DarkOutline = Color(0xFF2D3748)

val AmberGold = Color(0xFFF5A623)
val AmberGoldDim = Color(0x33F5A623)
val SoftBlue = Color(0xFF60A5FA)
val SoftBlueDim = Color(0x2860A5FA)
val MintGreen = Color(0xFF34D399)
val MintGreenDim = Color(0x2834D399)
val CoralRed = Color(0xFFF87171)
val CoralRedDim = Color(0x28F87171)

val TextPrimary = Color(0xFFF3F4F6)
val TextSecondary = Color(0xFFD1D5DB)
val TextMuted = Color(0xFF8B95A5)

private val OwODarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = Color(0xFF1A1204),
    primaryContainer = Color(0xFF3D2A09),
    onPrimaryContainer = Color(0xFFFFDEA8),
    secondary = SoftBlue,
    onSecondary = Color(0xFF061B33),
    tertiary = MintGreen,
    onTertiary = Color(0xFF042419),
    background = DarkBg,
    onBackground = TextPrimary,
    surface = DarkSurface,
    onSurface = TextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = TextMuted,
    outline = DarkOutline,
    error = CoralRed,
    onError = Color(0xFF2B0A0A)
)

@Composable
fun OwOCalendarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OwODarkColorScheme,
        content = content
    )
}
