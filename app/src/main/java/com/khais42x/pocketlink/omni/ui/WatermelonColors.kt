package com.khais42x.pocketlink.omni.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class WatermelonColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val line: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val red: Color,
    val redGlow: Color,
    val green: Color,
    val greenDim: Color,
    val switchOff: Color,
    val shadow: Color,
) {
    companion object {
        val gold = Color(0xFFD4A017)
        val favoriteStar = Color(0xFFFFD23F)
        val emulationBg = Color(0xFF000000)
        val tvBg = Color(0xFF121116)
    }
}

val DarkWatermelonColors = WatermelonColors(
    isDark = true,
    bg = Color(0xFF141317),
    surface = Color(0xFF1E1D24),
    surface2 = Color(0xFF2A2833),
    surface3 = Color(0xFF343240),
    line = Color(0x14FFFFFF),
    text = Color(0xFFF6F5F3),
    text2 = Color(0xFFB3B1BD),
    text3 = Color(0xFF7A7885),
    red = Color(0xFFF44336),
    redGlow = Color(0x59F44336),
    green = Color(0xFF38BDF8),
    greenDim = Color(0x2E38BDF8),
    switchOff = Color(0x29FFFFFF),
    shadow = Color(0x73000000),
)

val LightWatermelonColors = WatermelonColors(
    isDark = false,
    bg = Color(0xFFE4E6EA),
    surface = Color(0xFFEFF1F4),
    surface2 = Color(0xFFD5D9E0),
    surface3 = Color(0xFFC9CED6),
    line = Color(0x1A000000),
    text = Color(0xFF1B1D22),
    text2 = Color(0xFF474C56),
    text3 = Color(0xFF636975),
    red = Color(0xFFE8392C),
    redGlow = Color(0x47E8392C),
    green = Color(0xFF0284C7),
    greenDim = Color(0x210284C7),
    switchOff = Color(0x29000000),
    shadow = Color(0x24000000),
)

val LocalWatermelonColors = staticCompositionLocalOf { DarkWatermelonColors }
