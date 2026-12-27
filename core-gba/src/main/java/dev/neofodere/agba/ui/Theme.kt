package dev.neofodere.agba.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.neofodere.agba.R
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.ThemeMode

val OmniBlueDark = Color(0xFF38BDF8)
val OmniBlueLight = Color(0xFF0284C7)
val AccentGreen = OmniBlueDark
val AccentGreenSoft = Color(0xFF38BDF8)
val DarkBg = Color(0xFF121316)
val DarkCard = Color(0xFF1A1C20)
val DarkSurfaceElevated = Color(0xFF23262B)
val DarkBorder = Color(0xFF2B2F36)

const val COVER_TOP_ARGB = 0xFF1E293B.toInt()
const val COVER_BOTTOM_ARGB = 0xFF0F172A.toInt()
val CoverGradientTop = Color(COVER_TOP_ARGB)
val CoverGradientBottom = Color(COVER_BOTTOM_ARGB)

private val DarkColors = darkColorScheme(
    primary = OmniBlueDark,
    onPrimary = Color(0xFF071722),
    primaryContainer = Color(0xFF0F2B3C),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = OmniBlueDark,
    onSecondary = Color(0xFF071722),
    secondaryContainer = Color(0xFF0F2B3C),
    onSecondaryContainer = Color(0xFFBAE6FD),
    background = DarkBg,
    onBackground = Color(0xFFF3F4F6),
    surface = DarkCard,
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = Color(0xFF9CA3AF),
    outline = DarkBorder,
    outlineVariant = DarkBorder,
)

private val LightColors = lightColorScheme(
    primary = OmniBlueLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0369A1),
    secondary = OmniBlueLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0369A1),
    background = Color(0xFFF3F5F4),
    onBackground = Color(0xFF141816),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141816),
    surfaceVariant = Color(0xFFE3EAE5),
    onSurfaceVariant = Color(0xFF4B5563),
    outline = Color(0xFFD1D5DB),
    outlineVariant = Color(0xFFE5E7EB),
)

@Composable
fun AgbaTheme(content: @Composable () -> Unit) {
    val mode = LocalContext.current.app.themeMode.value
    val dark = when (mode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalDarkTheme provides dark) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            content = content,
        )
    }
}

@Composable
fun containerColor(): Color = if (LocalDarkTheme.current) DarkCard else Color(0xFFFFFFFF)

@Composable
fun pillContainerColor(): Color = if (LocalDarkTheme.current) DarkSurfaceElevated else Color(0xFFE5ECE7)

@Composable
fun iconBadgeContainerColor(): Color =
    if (LocalDarkTheme.current) OmniBlueDark.copy(alpha = 0.16f) else Color(0xFFE0F2FE)

@Composable
fun iconBadgeContentColor(): Color =
    if (LocalDarkTheme.current) OmniBlueDark else OmniBlueLight

val LocalDarkTheme = staticCompositionLocalOf { false }

@Composable
fun ConsoleCover(platform: Platform, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(CoverGradientTop, CoverGradientBottom))),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(platform.iconRes),
            contentDescription = platform.label,
            modifier = Modifier.fillMaxSize(0.56f),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
fun BottomHintBar(
    backLabel: String = stringResource(R.string.hint_back),
    modifier: Modifier = Modifier,
) {
    val muted = if (LocalDarkTheme.current) Color(0xFF9CA3AF) else Color(0xFF5B5962)
    val pillBg = if (LocalDarkTheme.current) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f)
    val keyText = if (LocalDarkTheme.current) Color.White else Color(0xFF1B1A1F)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_gamepad),
                contentDescription = null,
                tint = muted,
                modifier = Modifier.size(16.dp),
            )
            Text(stringResource(R.string.hint_navigate), color = muted, fontSize = 12.sp)
        }
        KeyHintPill("A", stringResource(R.string.hint_accept), muted, pillBg, keyText)
        KeyHintPill("B", backLabel, muted, pillBg, keyText)
    }
}

@Composable
private fun KeyHintPill(key: String, label: String, muted: Color, pillBg: Color, keyText: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(pillBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(key, color = keyText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = muted, fontSize = 12.sp)
    }
}
