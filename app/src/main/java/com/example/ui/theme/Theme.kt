package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val IndustrialDarkColorScheme = darkColorScheme(
    primary = PrecisionBlue,
    onPrimary = OnPrecisionBlue,
    primaryContainer = PrecisionBlueContainer,
    onPrimaryContainer = PrecisionBlue,
    secondary = SurfaceControl,
    onSecondary = TextPureWhite,
    secondaryContainer = SurfaceCard,
    onSecondaryContainer = TextPureWhite,
    tertiary = InternationalOrange,
    onTertiary = TextPureWhite,
    tertiaryContainer = InternationalOrangeContainer,
    onTertiaryContainer = InternationalOrange,
    error = InternationalOrange,
    onError = TextPureWhite,
    errorContainer = InternationalOrangeContainer,
    onErrorContainer = InternationalOrange,
    background = OledBlack,
    onBackground = TextPureWhite,
    surface = SurfaceCard,
    onSurface = TextPureWhite,
    surfaceVariant = SurfaceControl,
    onSurfaceVariant = TextNeutralGray,
    surfaceContainerLowest = SurfaceRecessed,
    surfaceContainerLow = SurfaceCard,
    surfaceContainer = SurfaceCard,
    surfaceContainerHigh = SurfaceControl,
    surfaceContainerHighest = SurfaceSheet,
    outline = SurfaceBorder,
    outlineVariant = SurfaceDivider
)

// Unified Industrial Shape Scale (14dp buttons/controls, 20dp cards, 24dp sheets)
private val IndustrialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GeekToolboxTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = IndustrialDarkColorScheme,
        typography = AppTypography,
        shapes = IndustrialShapes,
        content = content
    )
}
