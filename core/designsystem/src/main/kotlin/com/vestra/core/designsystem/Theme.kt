package com.vestra.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val VestraLightColorScheme = lightColorScheme(
    primary = VestraColors.DeepCharcoal,
    onPrimary = VestraColors.CleanWhite,
    primaryContainer = VestraColors.MutedBeige,
    onPrimaryContainer = VestraColors.DeepCharcoal,
    secondary = VestraColors.RefinedBronze,
    onSecondary = VestraColors.CleanWhite,
    secondaryContainer = VestraColors.BronzeSoft,
    onSecondaryContainer = VestraColors.DeepCharcoal,
    tertiary = VestraColors.CharcoalMuted,
    onTertiary = VestraColors.CleanWhite,
    background = VestraColors.WarmOffWhite,
    onBackground = VestraColors.DeepCharcoal,
    surface = VestraColors.CleanWhite,
    onSurface = VestraColors.DeepCharcoal,
    surfaceVariant = VestraColors.SoftLinen,
    onSurfaceVariant = VestraColors.CharcoalMuted,
    outline = VestraColors.WarmStone,
    outlineVariant = VestraColors.MutedBeige,
    error = VestraColors.ErrorTerracotta,
    onError = VestraColors.CleanWhite,
    errorContainer = VestraColors.ErrorSoft,
    onErrorContainer = VestraColors.ErrorTerracotta
)

@Composable
fun VestraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VestraLightColorScheme,
        typography = VestraTypography,
        content = content
    )
}
