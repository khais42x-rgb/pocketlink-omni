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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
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

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE008070A))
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

            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.09f)))

            if (screen == MenuScreen.MAIN) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (isLandscape) 3 else 1),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = if (isLandscape) 22.dp else 16.dp, vertical = 12.dp),
                ) {
                    item(key = "resume") {
                        PauseActionRow(
                            label = stringResource(R.string.resume),
                            icon = R.drawable.ic_play,
                            highlighted = true,
                            onClick = actions.onResume,
                        )
                    }
                    item(key = "settings") {
                        PauseActionRow(
                            label = stringResource(R.string.settings),
                            icon = R.drawable.ic_settings,
                            onClick = actions.onSettings,
                        )
                    }
                    item(key = "save_state") {
                        PauseActionRow(
                            label = stringResource(R.string.save_state),
                            icon = R.drawable.ic_save,
                            onClick = { actions.onShowSlots(MenuScreen.SAVE) },
                        )
                    }
                    item(key = "load_state") {
                        PauseActionRow(
                            label = stringResource(R.string.load_state),
                            icon = R.drawable.ic_load,
                            onClick = { actions.onShowSlots(MenuScreen.LOAD) },
                        )
                    }
                    item(key = "quick_save") {
                        PauseActionRow(
                            label = stringResource(R.string.quick_save),
                            icon = R.drawable.ic_save,
                            onClick = actions.onQuickSave,
                        )
                    }
                    item(key = "quick_load") {
                        PauseActionRow(
                            label = stringResource(R.string.quick_load),
                            icon = R.drawable.ic_load,
                            onClick = actions.onQuickLoad,
                        )
                    }
                    item(key = "cheats") {
                        PauseActionRow(
                            label = stringResource(R.string.cheats),
                            icon = R.drawable.ic_code,
                            onClick = actions.onCheats,
                        )
                    }
                    if (hasSecondPlayer) {
                        item(key = "switch_player") {
                            PauseActionRow(
                                label = "${stringResource(R.string.switch_player)} (P${activePlayer + 1})",
                                icon = R.drawable.ic_swap,
                                accentTint = AccentGreen,
                                onClick = actions.onSwitchPlayer,
                            )
                        }
                    }
                    if (platform == Platform.GBA) {
                        item(key = "load_player_2") {
                            PauseActionRow(
                                label = stringResource(R.string.load_player_2),
                                icon = R.drawable.ic_link,
                                onClick = actions.onPickPlayer2,
                            )
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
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
                    }
                    item(key = "reset_game") {
                        PauseActionRow(
                            label = stringResource(R.string.reset_game),
                            icon = R.drawable.ic_refresh,
                            accentTint = Color(0xFFF87171),
                            onClick = actions.onReset,
                        )
                    }
                    item(key = "exit") {
                        PauseActionRow(
                            label = stringResource(R.string.exit),
                            icon = R.drawable.ic_exit,
                            accentTint = Color(0xFFEF4444),
                            onClick = actions.onQuit,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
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
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscape) 22.dp else 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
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
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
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
                modifier = Modifier.padding(top = 2.dp),
            ) {
                Text(
                    text = stringResource(R.string.paused_badge),
                    color = Color(0xFFEF4444),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                )
                Text(
                    text = formatPlayDuration(playTimeMs),
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 9.5.sp,
                    modifier = Modifier.padding(start = 10.dp),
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
private fun SlotItems(
    screen: MenuScreen,
    slots: List<SlotInfo>,
    actions: MenuActions,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(if (screen == MenuScreen.SAVE) R.string.save_state else R.string.load_state),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        TextButton(onClick = actions.onBackToMain) {
            Text(stringResource(R.string.back), color = AccentGreen)
        }
    }

    slots.forEach { item ->
        val df = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
        val dateText = item.modified?.let { df.format(Date(it)) } ?: stringResource(R.string.slot_empty)
        Surface(
            onClick = { actions.onSlot(screen, item.slot) },
            shape = RoundedCornerShape(12.dp),
            color = DarkCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, DarkBorder, RoundedCornerShape(12.dp)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 80.dp, height = 53.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(DarkSurfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    val thumb = item.thumbnail
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = "${item.slot}",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color(0xFF6B7280),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.slot_n, item.slot),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.modified != null) Color(0xFF9CA3AF) else Color(0xFF6B7280),
                    )
                }
            }
        }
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
            .heightIn(min = PauseMenuDefaults.PrimaryRowHeight)
            .border(if (highlighted) 1.5.dp else 1.dp, borderColor, PauseMenuDefaults.PrimaryShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PauseMenuDefaults.HorizontalPadding, vertical = 12.dp),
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
                maxLines = 2,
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD008070A))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = actions.onResume,
            ),
    ) {
        val clusterDp = (minOf(maxWidth, maxHeight) * 0.64f).coerceIn(320.dp, 400.dp)

        Box(
            modifier = Modifier
                .size(clusterDp)
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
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

            Canvas(modifier = Modifier.size(outerDiameter)) {
                val rOuter = outerRadiusDp.toPx()
                val rInner = innerRadiusDp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val ringWidth = rOuter - rInner
                val strokeRadius = rInner + ringWidth / 2f
                val topLeft = Offset(center.x - strokeRadius, center.y - strokeRadius)
                val arcSize = Size(strokeRadius * 2f, strokeRadius * 2f)

                drawCircle(
                    color = Color(0xFF1C1B20),
                    radius = rOuter,
                    center = center,
                )
                for (i in 0 until 8) {
                    val startAngle = -112.5f + i * 45f
                    drawArc(
                        color = Color(0x3DFFFFFF),
                        startAngle = startAngle,
                        sweepAngle = 45f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = ringWidth),
                    )
                    val rad = (startAngle * PI / 180.0).toFloat()
                    drawLine(
                        color = Color(0x2EFFFFFF),
                        start = Offset(center.x + rInner * cos(rad), center.y + rInner * sin(rad)),
                        end = Offset(center.x + rOuter * cos(rad), center.y + rOuter * sin(rad)),
                        strokeWidth = 2.dp.toPx(),
                    )
                }

                drawCircle(color = Color(0xFF16151A), radius = rInner, center = center)
                drawCircle(color = Color(0x2EFFFFFF), radius = rInner, center = center, style = Stroke(width = 2.dp.toPx()))
            }

            for (i in 0 until 8) {
                val angleDeg = -90f + i * 45f
                val angleRad = Math.toRadians(angleDeg.toDouble())
                val itemRadiusDp = 78.dp
                val x = (itemRadiusDp.value * cos(angleRad)).dp
                val y = (itemRadiusDp.value * sin(angleRad)).dp

                val item = wheelItems[i]
                Box(
                    modifier = Modifier
                        .offset(x = x, y = y)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { item.onClick() },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(item.icon),
                            contentDescription = item.label,
                            tint = if (item.active) AccentGreen else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = item.label,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (item.active) AccentGreen else Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            satellites.forEach { (dx, dy, slice) ->
                Box(
                    modifier = Modifier
                        .offset(x = dx, y = dy)
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(if (slice.active) AccentGreen.copy(alpha = 0.25f) else Color(0xFF1C1B20))
                        .border(1.5.dp, if (slice.active) AccentGreen else Color(0x2EFFFFFF), CircleShape)
                        .clickable { slice.onClick() },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(slice.icon),
                            contentDescription = slice.label,
                            tint = if (slice.active) AccentGreen else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = slice.label,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (slice.active) AccentGreen else Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            // Centre Hub Button
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF16151A))
                    .border(2.dp, Color(0x2EFFFFFF), CircleShape)
                    .clickable { actions.onToggleFastForward() },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("GBA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AccentGreen)
                    Text(
                        if (fastForwardLocked) "FAST" else "QUICK",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.7f),
                    )
                }
            }
        }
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
