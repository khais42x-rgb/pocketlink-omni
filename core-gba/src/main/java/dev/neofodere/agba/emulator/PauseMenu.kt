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

enum class MenuScreen { NONE, WHEEL, MAIN, SAVE, LOAD, LINK, FILES }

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
    val onToggleControls: () -> Unit,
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
                    item(key = "cheats") {
                        PauseActionRow(
                            label = stringResource(R.string.cheats),
                            icon = R.drawable.ic_code,
                            onClick = actions.onCheats,
                        )
                    }
                    item(key = "link") {
                        PauseActionRow(
                            label = stringResource(R.string.menu_link),
                            icon = R.drawable.ic_link,
                            onClick = { actions.onShowSlots(MenuScreen.LINK) },
                        )
                    }
                    item(key = "files") {
                        PauseActionRow(
                            label = stringResource(R.string.menu_files),
                            icon = R.drawable.ic_folder,
                            onClick = { actions.onShowSlots(MenuScreen.FILES) },
                        )
                    }
                    item(key = "edit_controls") {
                        PauseActionRow(
                            label = stringResource(R.string.edit_controls),
                            icon = R.drawable.ic_touch,
                            onClick = actions.onEditControls,
                        )
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Spacer(Modifier.height(12.dp))
                    }
                    item(key = "reset_game") {
                        PauseActionRow(
                            label = stringResource(R.string.reset_game),
                            icon = R.drawable.ic_refresh,
                            accentTint = Color(0xFFF44336),
                            onClick = actions.onReset,
                        )
                    }
                    item(key = "exit") {
                        PauseActionRow(
                            label = stringResource(R.string.exit),
                            icon = R.drawable.ic_exit,
                            accentTint = Color(0xFFF44336),
                            onClick = actions.onQuit,
                        )
                    }
                }
            } else if (screen == MenuScreen.SAVE || screen == MenuScreen.LOAD) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isLandscape) 22.dp else 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (screen == MenuScreen.SAVE) {
                        PauseActionRow(
                            label = stringResource(R.string.quick_save),
                            icon = R.drawable.ic_save,
                            onClick = actions.onQuickSave,
                        )
                        Spacer(Modifier.height(12.dp))
                    } else {
                        PauseActionRow(
                            label = stringResource(R.string.quick_load),
                            icon = R.drawable.ic_load,
                            onClick = actions.onQuickLoad,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    SlotItems(screen, slots, actions)
                }
            } else if (screen == MenuScreen.LINK) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isLandscape) 22.dp else 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (platform == Platform.GBA) {
                        PauseActionRow(
                            label = stringResource(R.string.load_player_2),
                            icon = R.drawable.ic_link,
                            onClick = actions.onPickPlayer2,
                        )
                    }
                    if (hasSecondPlayer) {
                        PauseActionRow(
                            label = "${stringResource(R.string.switch_player)} (P${activePlayer + 1})",
                            icon = R.drawable.ic_swap,
                            onClick = actions.onSwitchPlayer,
                        )
                    }
                    PauseActionRow(
                        label = stringResource(R.string.multiplayer),
                        icon = R.drawable.ic_link,
                        onClick = actions.onLink,
                    )
                    if (platform == Platform.GBA) {
                        PauseActionRow(
                            label = stringResource(R.string.ereader_card),
                            icon = R.drawable.ic_chip,
                            onClick = actions.onAccessory,
                        )
                    }
                    OutlinedButton(onClick = actions.onBackToMain) {
                        Text(stringResource(R.string.back), color = Color.White)
                    }
                }
            } else if (screen == MenuScreen.FILES) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isLandscape) 22.dp else 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PauseActionRow(
                        label = stringResource(R.string.import_save),
                        icon = R.drawable.ic_load,
                        onClick = actions.onImportSave,
                    )
                    PauseActionRow(
                        label = stringResource(R.string.export_save),
                        icon = R.drawable.ic_save,
                        onClick = actions.onExportSave,
                    )
                    PauseActionRow(
                        label = stringResource(R.string.screenshot),
                        icon = R.drawable.ic_camera,
                        onClick = actions.onScreenshot,
                    )
                    OutlinedButton(onClick = actions.onBackToMain) {
                        Text(stringResource(R.string.back), color = Color.White)
                    }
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
                    color = Color(0xFFF44336),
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
    val rowShape = RoundedCornerShape(10.dp)
    val rowBg = Color.White.copy(alpha = if (highlighted) 0.10f else 0.045f)
    val iconColor = accentTint ?: Color.White.copy(alpha = 0.85f)
    val textColor = accentTint ?: Color.White

    Surface(
        onClick = onClick,
        shape = rowShape,
        color = rowBg,
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .then(
                if (highlighted) Modifier.border(1.dp, Color(0xFFF44336).copy(alpha = 0.6f), rowShape)
                else Modifier
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (highlighted) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 20.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFFF44336)),
                )
                Spacer(Modifier.width(10.dp))
            }
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(13.dp))
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PauseActionGroup(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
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
            .height(42.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(13.dp))
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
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
        WheelSlice("REW", R.drawable.ic_rewind, onClick = actions.onToggleRewind),
        WheelSlice("LINK", R.drawable.ic_link, onClick = actions.onLink),
        WheelSlice("SAVE", R.drawable.ic_save, onClick = actions.onQuickSave),
        WheelSlice("LAYOUT", R.drawable.ic_touch, onClick = actions.onEditControls),
        WheelSlice("MENU", R.drawable.ic_menu, onClick = actions.onOpenMain),
        WheelSlice("SCREENSHOT", R.drawable.ic_camera, onClick = actions.onScreenshot),
        WheelSlice("LOAD", R.drawable.ic_load, onClick = actions.onQuickLoad),
        WheelSlice("PAD", R.drawable.ic_gamepad, onClick = actions.onToggleControls),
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
        val maxCluster = maxWidth - 32.dp
        val rawCluster = minOf(maxWidth, maxHeight) * 0.64f
        val clusterDp = if (maxWidth < maxHeight) {
            minOf(rawCluster, maxCluster).coerceIn(320.dp, 400.dp)
        } else {
            rawCluster.coerceIn(320.dp, 400.dp)
        }
        val outerDiameter = clusterDp * 0.78f
        val outerRadiusDp = outerDiameter / 2f
        val innerRadiusDp = outerRadiusDp * 0.368f
        val itemRadiusDp = innerRadiusDp + (outerRadiusDp - innerRadiusDp) * 0.48f

        val satGap = if (maxWidth < maxHeight) 10.dp else 12.dp
        val satDistDp = outerRadiusDp + 27.dp + satGap
        val diagDp = satDistDp * 0.7071f

        val satellites = listOf(
            Triple(-diagDp, -diagDp, WheelSlice("MUTE", R.drawable.ic_volume_off, muted, actions.onToggleMute)),
            Triple(diagDp, -diagDp, WheelSlice("SOLAR", R.drawable.ic_sun, solarOn, actions.onToggleSolar)),
            Triple(-diagDp, diagDp, WheelSlice("FPS", R.drawable.ic_speed, showFps, actions.onToggleFps)),
            Triple(diagDp, diagDp, WheelSlice("ACCESSORY", R.drawable.ic_chip, false, actions.onAccessory)),
        )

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
            Canvas(modifier = Modifier.size(outerDiameter)) {
                val rOuter = outerRadiusDp.toPx()
                val rInner = innerRadiusDp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)

                val pieColor = Color(0xFFC8C8CE)
                val dividerColor = Color(0xFF18181B)

                drawCircle(
                    color = pieColor,
                    radius = rOuter,
                    center = center,
                )
                for (i in 0 until 8) {
                    val startAngle = -112.5f + i * 45f
                    val rad = (startAngle * PI / 180.0).toFloat()
                    drawLine(
                        color = dividerColor,
                        start = Offset(center.x + rInner * cos(rad), center.y + rInner * sin(rad)),
                        end = Offset(center.x + rOuter * cos(rad), center.y + rOuter * sin(rad)),
                        strokeWidth = 3.5.dp.toPx(),
                    )
                }

                drawCircle(color = Color(0xFF222226), radius = rInner, center = center)
                drawCircle(color = dividerColor, radius = rInner, center = center, style = Stroke(width = 3.5.dp.toPx()))
            }

            for (i in 0 until 8) {
                val angleDeg = -90f + i * 45f
                val angleRad = Math.toRadians(angleDeg.toDouble())
                val x = (itemRadiusDp.value * cos(angleRad)).dp
                val y = (itemRadiusDp.value * sin(angleRad)).dp

                val item = wheelItems[i]
                val itemContentColor = Color(0xFF222226)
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
                            tint = itemContentColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = item.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = itemContentColor,
                        )
                    }
                }
            }

            satellites.forEach { (dx, dy, slice) ->
                val isActive = slice.active
                val satBg = Color(0xFFC8C8CE)
                val satBorder = if (isActive) Color(0xFF38BDF8) else Color(0xFF18181B)
                val satContent = Color(0xFF222226)

                Box(
                    modifier = Modifier
                        .offset(x = dx, y = dy)
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(satBg)
                        .border(if (isActive) 1.5.dp else 1.dp, satBorder, CircleShape)
                        .clickable { slice.onClick() },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            painter = painterResource(slice.icon),
                            contentDescription = slice.label,
                            tint = satContent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = slice.label,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = satContent,
                        )
                    }
                }
            }

            // Center FFWD Button
            Box(
                modifier = Modifier
                    .size(innerRadiusDp * 2f)
                    .clip(CircleShape)
                    .background(if (fastForwardLocked) AccentGreen else Color(0xFF222226))
                    .clickable { actions.onToggleFastForward() },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fast_forward),
                        contentDescription = "Fast Forward",
                        tint = if (fastForwardLocked) Color.White else Color(0xFFC8C8CE),
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "FFWD",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (fastForwardLocked) Color.White else Color(0xFFC8C8CE),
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
