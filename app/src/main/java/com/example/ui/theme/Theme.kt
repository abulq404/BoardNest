package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BoardNestColorScheme = darkColorScheme(
    primary = BnGold,
    onPrimary = BnBackground,
    primaryContainer = BnSurfaceElevated,
    onPrimaryContainer = BnGold,
    secondary = SeatEmerald,
    onSecondary = BnBackground,
    secondaryContainer = BnSurface,
    onSecondaryContainer = BnTextPrimary,
    tertiary = SeatSky,
    onTertiary = BnBackground,
    error = SeatCoral,
    onError = BnBackground,
    background = BnBackground,
    onBackground = BnTextPrimary,
    surface = BnSurface,
    onSurface = BnTextPrimary,
    surfaceVariant = BnSurfaceElevated,
    onSurfaceVariant = BnTextSecondary,
    outline = BnBorder,
    outlineVariant = BnBorder,
)

private val BoardNestShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun BoardNestTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = BoardNestColorScheme,
        typography = BoardNestTypography,
        shapes = BoardNestShapes,
        content = content,
    )
}
