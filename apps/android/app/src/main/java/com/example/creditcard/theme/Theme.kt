package com.example.creditcard.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ColorDarkPrimaryContainer = Color(0xFF232834)
private val ColorDarkOutline = Color(0xFF3A4150)
private val ColorDarkErrorContainer = Color(0xFF3B191E)
private val ColorDarkErrorText = Color(0xFFFCA5A5)
private val ColorLightPrimaryContainer = Color(0xFFE5E7EB)
private val ColorLightPrimaryText = Color(0xFF111827)
private val ColorLightOutline = Color(0xFFD1D5DB)
private val ColorLightError = Color(0xFFDC2626)
private val ColorLightErrorContainer = Color(0xFFFEF2F2)
private val ColorLightErrorText = Color(0xFF991B1B)

private val DarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    secondary = NeonPurple,
    error = NeonRed,
    background = DarkBg,
    surface = DarkCardBg,
    onPrimary = DarkBg,
    onSecondary = DarkBg,
    onBackground = TextWhite,
    onSurface = TextWhite,
    primaryContainer = ColorDarkPrimaryContainer,
    onPrimaryContainer = TextWhite,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = TextWhite,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = TextGray,
    outline = ColorDarkOutline,
    outlineVariant = DarkDivider,
    errorContainer = ColorDarkErrorContainer,
    onErrorContainer = ColorDarkErrorText,
    surfaceContainerLowest = DarkBg,
    surfaceContainerLow = DarkCardBg,
    surfaceContainer = DarkCardBg,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = DarkSurfaceVariant,
    inverseSurface = LightCardBg,
    inverseOnSurface = TextDark
)

private val LightColorScheme = lightColorScheme(
    primary = GoldPrimary,
    secondary = NavySecondary,
    error = ColorLightError,
    background = LightBg,
    surface = LightCardBg,
    onPrimary = LightCardBg,
    onSecondary = LightCardBg,
    onBackground = TextDark,
    onSurface = TextDark,
    primaryContainer = ColorLightPrimaryContainer,
    onPrimaryContainer = ColorLightPrimaryText,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = TextDark,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextMuted,
    outline = ColorLightOutline,
    outlineVariant = LightDivider,
    errorContainer = ColorLightErrorContainer,
    onErrorContainer = ColorLightErrorText,
    surfaceContainerLowest = LightCardBg,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightCardBg,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = LightSurfaceVariant,
    inverseSurface = TextDark,
    inverseOnSurface = TextWhite
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * 卡包全局主题：浅色纯净留白与深色炭黑高对比体系。
 */
@Composable
fun CreditCardTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
