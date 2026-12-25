package com.khais42x.pocketlink.omni.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

val watermelon: WatermelonColors
    @Composable get() = LocalWatermelonColors.current

private fun watermelonDarkScheme(colors: WatermelonColors): ColorScheme = darkColorScheme(
    primary = colors.green,
    onPrimary = Color.Black,
    secondary = colors.green,
    onSecondary = Color.Black,
    background = colors.bg,
    onBackground = colors.text,
    surface = colors.surface,
    onSurface = colors.text,
    surfaceVariant = colors.surface2,
    onSurfaceVariant = colors.text2,
    outline = colors.line,
    outlineVariant = colors.line,
    error = colors.red,
    onError = Color.White,
)

private fun watermelonLightScheme(colors: WatermelonColors): ColorScheme = lightColorScheme(
    primary = colors.green,
    onPrimary = Color.White,
    secondary = colors.green,
    onSecondary = Color.White,
    background = colors.bg,
    onBackground = colors.text,
    surface = colors.surface,
    onSurface = colors.text,
    surfaceVariant = colors.surface2,
    onSurfaceVariant = colors.text2,
    outline = colors.line,
    outlineVariant = colors.line,
    error = colors.red,
    onError = Color.White,
)

@Composable
fun OmniTheme(
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val watermelonColors = if (isDarkTheme) DarkWatermelonColors else LightWatermelonColors
    val colorScheme = if (isDarkTheme) watermelonDarkScheme(watermelonColors) else watermelonLightScheme(watermelonColors)

    CompositionLocalProvider(LocalWatermelonColors provides watermelonColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
