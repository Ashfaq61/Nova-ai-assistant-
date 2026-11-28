package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NovaDarkColorScheme = darkColorScheme(
    primary = NovaCyan,
    onPrimary = NovaOnCyan,
    primaryContainer = NovaCyanContainer,
    onPrimaryContainer = NovaCyan,
    secondary = NovaEmerald,
    onSecondary = NovaOnEmerald,
    secondaryContainer = NovaEmeraldContainer,
    onSecondaryContainer = NovaEmerald,
    tertiary = NovaAmber,
    onTertiary = NovaObsidian,
    tertiaryContainer = NovaAmberContainer,
    onTertiaryContainer = NovaAmber,
    error = NovaRose,
    onError = Color.White,
    errorContainer = NovaRoseContainer,
    onErrorContainer = NovaRose,
    background = NovaObsidian,
    onBackground = NovaTextPrimary,
    surface = NovaSurface,
    onSurface = NovaTextPrimary,
    surfaceVariant = NovaSurfaceElevated,
    onSurfaceVariant = NovaTextSecondary,
    surfaceContainerLow = NovaMidnight,
    surfaceContainer = NovaSurface,
    surfaceContainerHigh = NovaSurfaceElevated,
    surfaceContainerHighest = NovaSurfaceHighest,
    outline = NovaBorder,
    outlineVariant = NovaBorder.copy(alpha = 0.6f),
)

private val NovaLightColorScheme = lightColorScheme(
    primary = NovaLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = NovaLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337),
    background = NovaLightBg,
    onBackground = NovaLightText,
    surface = NovaLightSurface,
    onSurface = NovaLightText,
    surfaceVariant = NovaLightSurfaceVariant,
    onSurfaceVariant = NovaLightTextMuted,
    outline = Color(0xFFCBD5E1),
)

val NovaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun NovaEarningTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) NovaDarkColorScheme else NovaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NovaTypography,
        shapes = NovaShapes,
        content = content,
    )
}
