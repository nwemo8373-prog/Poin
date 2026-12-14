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
    primary = ElectricBlue,
    onPrimary = PureWhite,
    primaryContainer = ElectricGlow,
    onPrimaryContainer = ElectricCyan,
    secondary = ElectricCyan,
    onSecondary = ObsidianBlack,
    secondaryContainer = ObsidianCard,
    onSecondaryContainer = PureWhite,
    tertiary = VioletVoip,
    onTertiary = PureWhite,
    background = ObsidianBlack,
    onBackground = PureWhite,
    surface = ObsidianSurface,
    onSurface = PureWhite,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = SlateMuted,
    outline = ObsidianBorder,
    error = CrimsonAlert,
    onError = PureWhite
)

private val NegmLightColorScheme = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = PureWhite,
    primaryContainer = LightSurface,
    onPrimaryContainer = ElectricBlue,
    secondary = ElectricCyan,
    onSecondary = ObsidianBlack,
    secondaryContainer = LightSurface,
    onSecondaryContainer = InkDark,
    tertiary = VioletVoip,
    onTertiary = PureWhite,
    background = SoftWhite,
    onBackground = InkDark,
    surface = PureWhite,
    onSurface = InkDark,
    surfaceVariant = LightSurface,
    onSurfaceVariant = SlateMuted,
    outline = LightBorder,
    error = CrimsonAlert,
    onError = PureWhite
)

private val NegmShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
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
