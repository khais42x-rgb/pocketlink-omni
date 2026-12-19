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

val AccentGreen = Color(0xFF4ADE80)
val AccentGreenSoft = Color(0xFF7FD17F)
val DarkBg = Color(0xFF121316)
val DarkCard = Color(0xFF1A1C20)
val DarkSurfaceElevated = Color(0xFF23262B)
val DarkBorder = Color(0xFF2B2F36)

private val DarkColors = darkColorScheme(
    primary = AccentGreen,
    onPrimary = Color(0xFF052E16),
    primaryContainer = Color(0xFF1B3B26),
    onPrimaryContainer = Color(0xFFBBF7D0),
    secondary = AccentGreenSoft,
    onSecondary = Color(0xFF0B2E17),
    secondaryContainer = Color(0xFF223328),
    onSecondaryContainer = Color(0xFFD3F4D8),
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
    primary = Color(0xFF22A050),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFBBF7D0),
    onPrimaryContainer = Color(0xFF052E16),
    secondary = Color(0xFF3E6B4C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E8D0),
    onSecondaryContainer = Color(0xFF101F10),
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
    if (LocalDarkTheme.current) AccentGreen.copy(alpha = 0.16f) else Color(0xFFDCFCE7)

@Composable
fun iconBadgeContentColor(): Color =
    if (LocalDarkTheme.current) AccentGreen else Color(0xFF16A34A)

val LocalDarkTheme = staticCompositionLocalOf { false }

const val COVER_TOP_ARGB = 0xFF22422E.toInt()
const val COVER_BOTTOM_ARGB = 0xFF132219.toInt()
val CoverGradientTop = Color(COVER_TOP_ARGB)
val CoverGradientBottom = Color(COVER_BOTTOM_ARGB)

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
    val muted = Color(0xFF9CA3AF)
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
        KeyHintPill("A", stringResource(R.string.hint_accept), muted)
        KeyHintPill("B", backLabel, muted)
    }
}

@Composable
private fun KeyHintPill(key: String, label: String, muted: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(key, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = muted, fontSize = 12.sp)
    }
}
