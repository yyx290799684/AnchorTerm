package com.yangyx.AnchorTerm.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.model.ThemeMode

private val MobileTermDarkColorScheme = darkColorScheme(
    primary = PhosphorCyan,
    onPrimary = Color(0xFF062530),
    primaryContainer = PhosphorCyanContainer,
    onPrimaryContainer = OnPhosphorCyanContainer,
    secondary = TerminalEmerald,
    onSecondary = Color(0xFF052E22),
    secondaryContainer = TerminalEmeraldContainer,
    onSecondaryContainer = OnTerminalEmeraldContainer,
    tertiary = SecurityAmber,
    onTertiary = Color(0xFF2E1A00),
    tertiaryContainer = SecurityAmberContainer,
    onTertiaryContainer = OnSecurityAmberContainer,
    error = AlertCoral,
    onError = Color(0xFF3E0A0D),
    errorContainer = AlertCoralContainer,
    onErrorContainer = OnAlertCoralContainer,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceContainerHigh,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurfaceContainerLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    surfaceContainerHighest = ObsidianSurfaceContainerHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant
)

private val MobileTermLightColorScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = OnCyanContainerLight,
    secondary = EmeraldSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = EmeraldContainerLight,
    onSecondaryContainer = OnEmeraldContainerLight,
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = SlateBgLight,
    onBackground = TextPrimaryLight,
    surface = SlateSurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SlateSurfaceContainerHighLight,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = SlateSurfaceLight,
    surfaceContainerLow = SlateSurfaceContainerLowLight,
    surfaceContainer = SlateSurfaceContainerLight,
    surfaceContainerHigh = SlateSurfaceContainerHighLight,
    surfaceContainerHighest = Color(0xFFD0DCE9),
    outline = SlateOutlineLight,
    outlineVariant = SlateOutlineVariantLight
)

val MobileTermShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MobileTermTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) MobileTermDarkColorScheme else MobileTermLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MobileTermTypography,
        shapes = MobileTermShapes,
        content = content
    )
}
