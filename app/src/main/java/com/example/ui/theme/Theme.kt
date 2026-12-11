package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MaxxenMonochromeColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = PureBlack,
    primaryContainer = GraphiteHighlight,
    onPrimaryContainer = PureWhite,
    secondary = SilverAccent,
    onSecondary = PureBlack,
    secondaryContainer = ElevatedHudSurface,
    onSecondaryContainer = TextPrimary,
    tertiary = SilverAccent,
    onTertiary = PureBlack,
    background = PureBlack,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = MidnightCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = MidnightCard,
    surfaceContainerHigh = ElevatedHudSurface,
    outline = HudBorder,
    outlineVariant = HudBorderBright,
    error = AlertAsh,
    onError = PureBlack,
)

val MaxxenShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun MaxxenTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MaxxenMonochromeColorScheme,
        typography = MaxxenTypography,
        shapes = MaxxenShapes,
        content = content,
    )
}
