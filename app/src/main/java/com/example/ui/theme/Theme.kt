package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val NegmDarkColorScheme = darkColorScheme(
    primary = MetallicGold,
    onPrimary = ObsidianBlack,
    primaryContainer = MetallicGoldDim,
    onPrimaryContainer = MetallicGoldLight,
    secondary = MetallicGoldLight,
    onSecondary = ObsidianBlack,
    secondaryContainer = ObsidianCard,
    onSecondaryContainer = PureWhite,
    tertiary = EmeraldTrust,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = PureWhite,
    surface = ObsidianSurface,
    onSurface = PureWhite,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder,
    error = CrimsonAlert,
    onError = PureWhite
)

private val ColorMutedLight = androidx.compose.ui.graphics.Color(0xFF666666)

private val NegmLightColorScheme = lightColorScheme(
    primary = MetallicGoldDark,
    onPrimary = PureWhite,
    primaryContainer = LightSurface,
    onPrimaryContainer = MetallicGoldDark,
    secondary = MetallicGold,
    onSecondary = ObsidianBlack,
    secondaryContainer = LightSurface,
    onSecondaryContainer = InkDark,
    tertiary = EmeraldTrust,
    onTertiary = PureWhite,
    background = SoftWhite,
    onBackground = InkDark,
    surface = PureWhite,
    onSurface = InkDark,
    surfaceVariant = LightSurface,
    onSurfaceVariant = ColorMutedLight,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = CrimsonAlert,
    onError = PureWhite
)

private val NegmShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun NegmConnectTheme(
    darkTheme: Boolean = true,
    isArabic: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NegmDarkColorScheme else NegmLightColorScheme
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = negmTypography(isArabic),
            shapes = NegmShapes,
            content = content
        )
    }
}
