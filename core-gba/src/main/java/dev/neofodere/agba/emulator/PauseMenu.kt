package dev.neofodere.agba.emulator

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.neofodere.agba.R
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.library.formatPlayDuration
import dev.neofodere.agba.ui.AccentGreen
import dev.neofodere.agba.ui.BottomHintBar
import dev.neofodere.agba.ui.ConsoleCover
import dev.neofodere.agba.ui.DarkBg
import dev.neofodere.agba.ui.DarkBorder
import dev.neofodere.agba.ui.DarkCard
import dev.neofodere.agba.ui.DarkSurfaceElevated
import java.text.DateFormat
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class MenuScreen { NONE, WHEEL, MAIN, SAVE, LOAD }

class SlotInfo(val slot: Int, val modified: Long?, val thumbnail: ImageBitmap?)

class MenuActions(
    val onResume: () -> Unit,
    val onOpenWheel: () -> Unit,
    val onOpenMain: () -> Unit,
    val onShowSlots: (MenuScreen) -> Unit,
    val onBackToMain: () -> Unit,
    val onSlot: (MenuScreen, Int) -> Unit,
    val onQuickSave: () -> Unit,
    val onQuickLoad: () -> Unit,
    val onReset: () -> Unit,
    val onToggleFastForward: () -> Unit,
    val onToggleRewind: () -> Unit,
    val onToggleMute: () -> Unit,
    val onToggleFps: () -> Unit,
    val onToggleSolar: () -> Unit,
    val onAccessory: () -> Unit,
    val onImportSave: () -> Unit,
    val onExportSave: () -> Unit,
    val onLink: () -> Unit,
    val onSwitchPlayer: () -> Unit,
    val onPickPlayer2: () -> Unit,
    val onScreenshot: () -> Unit,
    val onCheats: () -> Unit,
    val onSettings: () -> Unit,
    val onEditControls: () -> Unit,
    val onQuit: () -> Unit,
)

@Composable
fun PauseMenu(
    screen: MenuScreen,
    title: String,
    platform: Platform,
    cover: ImageBitmap?,
    playTimeMs: Long,
    fastForwardLocked: Boolean,
    muted: Boolean,
    showFps: Boolean,
    solarOn: Boolean,
    hasSecondPlayer: Boolean,
    activePlayer: Int,
    slots: List<SlotInfo>,
    actions: MenuActions,
) {
    if (screen == MenuScreen.WHEEL) {
        RadialWheelOverlay(
            platform = platform,
            fastForwardLocked = fastForwardLocked,
            muted = muted,
            showFps = showFps,
            solarOn = solarOn,
            hasSecondPlayer = hasSecondPlayer,
            activePlayer = activePlayer,
            actions = actions,
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBg.copy(alpha = 0.94f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            PauseHeader(
                title = title,
                platform = platform,
                cover = cover,
                playTimeMs = playTimeMs,
                hasSecondPlayer = hasSecondPlayer,
                activePlayer = activePlayer,
                onOpenWheel = actions.onOpenWheel,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (screen == MenuScreen.MAIN) {
                    MainPauseItems(
                        platform = platform,
                        fastForwardLocked = fastForwardLocked,
                        hasSecondPlayer = hasSecondPlayer,
                        activePlayer = activePlayer,
                        actions = actions,
                    )
                } else {
                    SlotItems(screen, slots, actions)
                }
            }

            BottomHintBar(backLabel = stringResource(R.string.hint_resume))
        }
    }
}

@Composable
private fun PauseHeader(
    title: String,
    platform: Platform,
    cover: ImageBitmap?,
    playTimeMs: Long,
    hasSecondPlayer: Boolean,
    activePlayer: Int,
    onOpenWheel: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, DarkBorder, RoundedCornerShape(10.dp)),
        ) {
            if (cover != null) {
                Image(
                    bitmap = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                ConsoleCover(platform)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (hasSecondPlayer) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(AccentGreen.copy(alpha = 0.2f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.active_player_badge, activePlayer + 1),
                            color = AccentGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.paused_badge),
                    color = Color(0xFFEF4444),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatPlayDuration(playTimeMs),
                    color = Color(0xFF9CA3AF),
                    fontSize = 11.sp,
                )
            }
        }
        IconButton(onClick = onOpenWheel) {
            Icon(
                painter = painterResource(R.drawable.ic_wheel),
                contentDescription = stringResource(R.string.quick_wheel),
                tint = AccentGreen,
            )
        }
    }
}

@Composable
private fun MainPauseItems(
    platform: Platform,
    fastForwardLocked: Boolean,
    hasSecondPlayer: Boolean,
    activePlayer: Int,
    actions: MenuActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PauseActionRow(
            label = stringResource(R.string.resume),
            icon = R.drawable.ic_play,
            highlighted = true,
            onClick = actions.onResume,
        )
        PauseActionRow(
            label = stringResource(R.string.settings),
            icon = R.drawable.ic_settings,
            onClick = actions.onSettings,
        )
        PauseActionRow(
            label = stringResource(R.string.save_state),
            icon = R.drawable.ic_save,
            onClick = { actions.onShowSlots(MenuScreen.SAVE) },
        )
        PauseActionRow(
            label = stringResource(R.string.load_state),
            icon = R.drawable.ic_load,
            onClick = { actions.onShowSlots(MenuScreen.LOAD) },
        )
        PauseActionRow(
            label = stringResource(R.string.quick_save),
            icon = R.drawable.ic_save,
            onClick = actions.onQuickSave,
        )
        PauseActionRow(
            label = stringResource(R.string.quick_load),
            icon = R.drawable.ic_load,
            onClick = actions.onQuickLoad,
        )
        PauseActionRow(
            label = stringResource(R.string.cheats),
            icon = R.drawable.ic_code,
            onClick = actions.onCheats,
        )

        if (hasSecondPlayer) {
            PauseActionRow(
                label = "${stringResource(R.string.switch_player)} (P${activePlayer + 1})",
                icon = R.drawable.ic_swap,
                accentTint = AccentGreen,
                onClick = actions.onSwitchPlayer,
            )
        }
        if (platform == Platform.GBA) {
            PauseActionRow(
                label = stringResource(R.string.load_player_2),
                icon = R.drawable.ic_link,
                onClick = actions.onPickPlayer2,
            )
        }

        Spacer(Modifier.height(4.dp))

        PauseActionGroup {
            PauseSubRow(
                label = stringResource(if (fastForwardLocked) R.string.fast_forward_on else R.string.fast_forward_off),
                icon = R.drawable.ic_fast_forward,
                onClick = actions.onToggleFastForward,
            )
            PauseSubRow(
                label = stringResource(R.string.screenshot),
                icon = R.drawable.ic_camera,
                onClick = actions.onScreenshot,
            )
            PauseSubRow(
                label = stringResource(R.string.edit_controls),
                icon = R.drawable.ic_touch,
                onClick = actions.onEditControls,
            )
            PauseSubRow(
                label = stringResource(R.string.import_save),
                icon = R.drawable.ic_load,
                onClick = actions.onImportSave,
            )
            PauseSubRow(
                label = stringResource(R.string.export_save),
                icon = R.drawable.ic_save,
                onClick = actions.onExportSave,
            )
            if (platform == Platform.GBA) {
                PauseSubRow(
                    label = stringResource(R.string.ereader_card),
                    icon = R.drawable.ic_chip,
                    onClick = actions.onAccessory,
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        PauseActionRow(
            label = stringResource(R.string.reset_game),
            icon = R.drawable.ic_refresh,
            accentTint = Color(0xFFF87171),
            onClick = actions.onReset,
        )
        PauseActionRow(
            label = stringResource(R.string.exit),
            icon = R.drawable.ic_exit,
            accentTint = Color(0xFFEF4444),
            onClick = actions.onQuit,
        )
    }
}

private object PauseMenuDefaults {
    val PrimaryRowHeight = 52.dp
    val SecondaryRowHeight = 46.dp
    val HorizontalPadding = 16.dp
    val PrimaryIconSize = 20.dp
    val SecondaryIconSize = 18.dp
    val IconToLabelSpacing = 14.dp
    val CornerRadius = 14.dp
    val PrimaryShape = RoundedCornerShape(CornerRadius)
    val IndicatorWidth = 3.dp
    val IndicatorHeight = 20.dp
    val IndicatorRadius = 2.dp
}

@Composable
private fun PauseActionRow(
    label: String,
    @DrawableRes icon: Int,
    highlighted: Boolean = false,
    accentTint: Color? = null,
    onClick: () -> Unit,
) {
    val borderColor = if (highlighted) AccentGreen else DarkBorder
    val contentColor = accentTint ?: Color.White
    Surface(
        onClick = onClick,
        shape = PauseMenuDefaults.PrimaryShape,
        color = DarkCard,
        modifier = Modifier
            .fillMaxWidth()
            .height(PauseMenuDefaults.PrimaryRowHeight)
            .border(if (highlighted) 1.5.dp else 1.dp, borderColor, PauseMenuDefaults.PrimaryShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PauseMenuDefaults.HorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PauseMenuDefaults.IconToLabelSpacing),
        ) {
            if (highlighted) {
                Box(
                    modifier = Modifier
                        .size(width = PauseMenuDefaults.IndicatorWidth, height = PauseMenuDefaults.IndicatorHeight)
                        .clip(RoundedCornerShape(PauseMenuDefaults.IndicatorRadius))
                        .background(AccentGreen),
                )
            }
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = if (highlighted) AccentGreen else contentColor,
                modifier = Modifier.size(PauseMenuDefaults.PrimaryIconSize),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PauseActionGroup(content: @Composable () -> Unit) {
    Surface(
        shape = PauseMenuDefaults.PrimaryShape,
        color = DarkCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DarkBorder, PauseMenuDefaults.PrimaryShape),
    ) {
        Column(Modifier.padding(vertical = 2.dp)) { content() }
    }
}

@Composable
private fun PauseSubRow(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(PauseMenuDefaults.SecondaryRowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = PauseMenuDefaults.HorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PauseMenuDefaults.IconToLabelSpacing),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color(0xFF9CA3AF),
            modifier = Modifier.size(PauseMenuDefaults.SecondaryIconSize),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = Color(0xFFE5E7EB),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private data class WheelSlice(
    val label: String,
    @DrawableRes val icon: Int,
    val active: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun RadialWheelOverlay(
    platform: Platform,
    fastForwardLocked: Boolean,
    muted: Boolean,
    showFps: Boolean,
    solarOn: Boolean,
    hasSecondPlayer: Boolean,
    activePlayer: Int,
    actions: MenuActions,
) {
    val wheelItems = listOf(
        WheelSlice("SAVE", R.drawable.ic_save) { actions.onShowSlots(MenuScreen.SAVE) },
        WheelSlice("LOAD", R.drawable.ic_load) { actions.onShowSlots(MenuScreen.LOAD) },
        WheelSlice("LINK", R.drawable.ic_link, onClick = actions.onLink),
        WheelSlice("CHEAT", R.drawable.ic_code, onClick = actions.onCheats),
        WheelSlice("MENU", R.drawable.ic_menu, onClick = actions.onOpenMain),
        WheelSlice("PAD", R.drawable.ic_gamepad, onClick = actions.onEditControls),
        WheelSlice("REW", R.drawable.ic_rewind, onClick = actions.onToggleRewind),
        WheelSlice("SHOT", R.drawable.ic_camera, onClick = actions.onScreenshot),
    )

    val satellites = listOf(
        Triple(-122.dp, -122.dp, WheelSlice("MUTE", R.drawable.ic_volume_off, muted, actions.onToggleMute)),
        Triple(122.dp, -122.dp, WheelSlice("SOLAR", R.drawable.ic_sun, solarOn, actions.onToggleSolar)),
        Triple(-122.dp, 122.dp, WheelSlice("FPS", R.drawable.ic_speed, showFps, actions.onToggleFps)),
        Triple(
            122.dp,
            122.dp,
            when {
                hasSecondPlayer -> WheelSlice("P${activePlayer + 1}/P${2 - activePlayer}", R.drawable.ic_swap, true, actions.onSwitchPlayer)
                platform == Platform.GBA -> WheelSlice("CARD", R.drawable.ic_chip, false, actions.onAccessory)
                else -> WheelSlice("RESET", R.drawable.ic_refresh, false, actions.onReset)
            },
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = actions.onResume,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(320.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            contentAlignment = Alignment.Center,
        ) {
            val outerDiameter = 228.dp
            val innerRadiusDp = 42.dp
            val outerRadiusDp = 114.dp
            val midRadiusDp = (innerRadiusDp + outerRadiusDp) / 2f

            Canvas(modifier = Modifier.size(outerDiameter)) {
                val rOuter = outerRadiusDp.toPx()
                val rInner = innerRadiusDp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val ringWidth = rOuter - rInner
                val strokeRadius = rInner + ringWidth / 2f
                val topLeft = Offset(center.x - strokeRadius, center.y - strokeRadius)
                val arcSize = Size(strokeRadius * 2f, strokeRadius * 2f)

                drawCircle(
                    color = Color(0xFF20242A),
                    radius = rOuter,
                    center = center,
                )
                for (i in 0 until 8) {
                    val startAngle = -112.5f + i * 45f
                    drawArc(
                        color = Color(0xFF2A2F37),
                        startAngle = startAngle,
                        sweepAngle = 45f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = ringWidth),
                    )
                    val rad = (startAngle * PI / 180.0).toFloat()
                    drawLine(
                        color = Color(0xFF121316),
                        start = Offset(center.x + rInner * cos(rad), center.y + rInner * sin(rad)),
                        end = Offset(center.x + rOuter * cos(rad), center.y + rOuter * sin(rad)),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
                drawCircle(
                    color = Color(0xFF121316),
                    radius = rOuter,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = Color(0xFF121316),
                    radius = rInner,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            wheelItems.forEachIndexed { index, item ->
                val angleRad = (-90.0 + index * 45.0) * PI / 180.0
                Box(
                    modifier = Modifier
                        .offset {
                            val rPx = midRadiusDp.toPx()
                            IntOffset(
                                (rPx * cos(angleRad)).roundToInt(),
                                (rPx * sin(angleRad)).roundToInt(),
                            )
                        }
                        .size(54.dp)
                        .clip(CircleShape)
                        .clickable(onClick = item.onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            painter = painterResource(item.icon),
                            contentDescription = item.label,
                            tint = if (item.active) AccentGreen else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = item.label,
                            color = if (item.active) AccentGreen else Color(0xFFE5E7EB),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            Surface(
                onClick = actions.onToggleFastForward,
                shape = CircleShape,
                color = if (fastForwardLocked) AccentGreen else DarkSurfaceElevated,
                modifier = Modifier
                    .size(78.dp)
                    .border(2.dp, if (fastForwardLocked) AccentGreen else DarkBorder, CircleShape),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fast_forward),
                        contentDescription = "FF",
                        tint = if (fastForwardLocked) Color(0xFF052E16) else Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "FF",
                        color = if (fastForwardLocked) Color(0xFF052E16) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            satellites.forEach { (dx, dy, item) ->
                Surface(
                    onClick = item.onClick,
                    shape = CircleShape,
                    color = if (item.active) AccentGreen.copy(alpha = 0.22f) else DarkCard,
                    modifier = Modifier
                        .offset(x = dx, y = dy)
                        .size(56.dp)
                        .border(
                            1.5.dp,
                            if (item.active) AccentGreen else DarkBorder,
                            CircleShape,
                        ),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(item.icon),
                            contentDescription = item.label,
                            tint = if (item.active) AccentGreen else Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = item.label,
                            color = if (item.active) AccentGreen else Color(0xFFE5E7EB),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotItems(screen: MenuScreen, slots: List<SlotInfo>, actions: MenuActions) {
    val saving = screen == MenuScreen.SAVE
    Text(
        text = stringResource(if (saving) R.string.save_state else R.string.load_state),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    )
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    PauseActionGroup {
        for (info in slots) {
            val enabled = saving || info.modified != null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { actions.onSlot(screen, info.slot) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 96.dp, height = 64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(DarkSurfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    if (info.thumbnail != null) {
                        Image(
                            bitmap = info.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Column {
                    Text(
                        stringResource(R.string.slot_n, info.slot),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (enabled) Color.White else Color(0xFF6B7280),
                    )
                    Text(
                        text = info.modified?.let { format.format(Date(it)) } ?: stringResource(R.string.slot_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9CA3AF),
                    )
                }
            }
        }
    }
    OutlinedButton(onClick = actions.onBackToMain) {
        Text(stringResource(R.string.back), color = Color.White)
    }
}

@Composable
fun EditBar(
    selected: Control?,
    linked: Boolean,
    onToggleLink: () -> Unit,
    onSmaller: () -> Unit,
    onLarger: () -> Unit,
    onToggleVisible: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.padding(12.dp),
        shape = RoundedCornerShape(20.dp),
        color = DarkCard.copy(alpha = 0.95f),
        tonalElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = selected?.let { stringResource(R.string.edit_selected, stringResource(it.title)) }
                    ?: stringResource(R.string.edit_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSmaller, enabled = selected != null) { Text(stringResource(R.string.smaller)) }
                OutlinedButton(onClick = onLarger, enabled = selected != null) { Text(stringResource(R.string.larger)) }
                OutlinedButton(onClick = onToggleVisible, enabled = selected != null) { Text(stringResource(R.string.show_hide)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onToggleLink,
                    enabled = selected == Control.START || selected == Control.SELECT,
                ) { Text(stringResource(if (linked) R.string.unlink_controls else R.string.link_controls)) }
                OutlinedButton(onClick = onReset) { Text(stringResource(R.string.reset)) }
                Button(onClick = onDone) { Text(stringResource(R.string.done)) }
            }
        }
    }
}

fun decodeThumbnail(path: String): ImageBitmap? =
    BitmapFactory.decodeFile(path)?.asImageBitmap()
