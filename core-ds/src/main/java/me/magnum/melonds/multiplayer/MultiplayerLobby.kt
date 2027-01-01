package me.magnum.melonds.multiplayer

import android.content.Context
import android.widget.Toast
import android.view.KeyEvent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.painterResource
import kotlin.math.min
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.PathEffect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.ui.romlist.composables.DsBoxArtAspectRatio
import me.magnum.melonds.ui.romlist.composables.romDisplayName
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import me.magnum.melonds.ui.theme.WatermelonMono
import me.magnum.melonds.ui.theme.SpaceGrotesk
import me.magnum.melonds.ui.theme.watermelon

private enum class LobbyDialog { NONE, CLOSE, DETAILS, PICK_GAME, DIAGNOSTICS }

private data class LobbyToast(val title: String, val message: String, val profile: MultiplayerProfile, val good: Boolean)

@Composable
fun MultiplayerLobby(
    viewModel: MultiplayerViewModel,
    wide: Boolean,
    pad: SharedFlow<Int>,
    actions: MultiplayerActions,
    gbaGames: List<GbaGameRef> = emptyList(),
    dsGames: List<Rom> = emptyList(),
    gbaHostGame: GbaGameRef? = null,
    onLaunchGbaHost: (GbaGameRef) -> Unit = {},
    coverRevision: Int = 0,
    onEdit: () -> Unit,
    onProfile: () -> Unit,
    onClosed: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var diagMenu by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val room by viewModel.room.collectAsState()
    val status by viewModel.status.collectAsState()
    val profile by viewModel.profile.collectAsState()
    val bios by viewModel.bios.collectAsState()
    val roms by viewModel.roms.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val failure by viewModel.failure.collectAsState()
    val activeOnlineCode by viewModel.activeOnlineCode.collectAsState()
    val info = room?.info
    val host = room?.role == MultiplayerRoom.Role.HOST || (room == null && status.optInt("mode") == 1)
    val seats = remember(status, room) { viewModel.players(status) }
    val connected = seats.count { it.status == 1 || it.status == 2 }
    val inGame = status.optBoolean("game")
    val interrupted = status.optBoolean("interrupted")
    val closed = room?.closed == true || (!host && seats.isNotEmpty() && seats.none { it.host && it.status != 4 })
    val hostName = info?.host?.nickname ?: seats.firstOrNull { it.host }?.profile?.nickname ?: profile.nickname
    val duplicate = seats.any { !it.local && it.status != 4 && it.profile.nickname.equals(profile.nickname, ignoreCase = true) }
    var dialog by remember { mutableStateOf(LobbyDialog.NONE) }
    var guestSelectedRom by remember { mutableStateOf<Rom?>(null) }
    var guestSelectedGba by remember { mutableStateOf<GbaGameRef?>(null) }
    var localRom by remember { mutableStateOf<Rom?>(null) }
    var coverEditRom by remember { mutableStateOf<Rom?>(null) }
    var coverEditGba by remember { mutableStateOf<GbaGameRef?>(null) }
    var pickerCoverRevision by remember { mutableStateOf(0) }
    val effectiveCoverRevision = coverRevision + pickerCoverRevision
    var toast by remember { mutableStateOf<LobbyToast?>(null) }
    var lastToast by remember { mutableStateOf<LobbyToast?>(null) }
    if (toast != null && toast != lastToast) lastToast = toast
    val known = remember { mutableStateMapOf<String, Int>() }
    val primary = remember { FocusRequester() }

    LaunchedEffect(info?.game, roms, guestSelectedRom) {
        localRom = guestSelectedRom ?: viewModel.find(info?.game) ?: roms.firstOrNull()
        if (!host) viewModel.shareGame(localRom != null)
    }
    LaunchedEffect(seats) {
        val previous = known.toMap()
        seats.forEach { seat ->
            val before = previous[seat.key]
            val now = seat.status
            if (!seat.local && previous.isNotEmpty() && (now == 1 || now == 2) && before != 1 && before != 2) {
                toast = LobbyToast(context.getString(R.string.mp_joined, seat.profile.nickname), seat.profile.message, seat.profile, true)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            if (!seat.local && now == 4 && before != null && before != 4) {
                toast = LobbyToast(context.getString(R.string.mp_left, seat.profile.nickname), "", seat.profile, false)
            }
        }
        previous.keys.filter { key -> seats.none { it.key == key } }.forEach { key ->
            if (previous[key] == 1 || previous[key] == 2) {
                val name = key.substringAfter(':')
                toast = LobbyToast(context.getString(R.string.mp_left, name), "", MultiplayerProfile(name, "", MultiplayerViewModel.nameColour(name), "", 1, 1), false)
            }
        }
        known.clear()
        seats.forEach { known[it.key] = it.status }
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2600)
            toast = null
        }
    }
    LaunchedEffect(dialog) {
        if (dialog == LobbyDialog.NONE) {
            withFrameNanos { }
            runCatching { primary.requestFocus() }
        }
    }
    LaunchedEffect(room == null) { if (room == null && !MultiplayerSession.active) onClosed() }

    fun openHost() {
        val current = info ?: return
        scope.launch {
            when (current.play) {
                MultiplayerRoom.Play.CHAT -> actions.launchFirmware()
                else -> viewModel.find(current.game)?.let(actions.launchRom)
            }
        }
    }

    fun openGuest(current: MultiplayerRoom.Info?) {
        val selectedRom = guestSelectedRom ?: localRom
        when (current?.play) {
            MultiplayerRoom.Play.DOWNLOAD, MultiplayerRoom.Play.CHAT -> if (bios) actions.launchFirmware() else actions.openBiosSettings()
            MultiplayerRoom.Play.ROM, MultiplayerRoom.Play.CROSS_TITLE -> {
                if (selectedRom != null) {
                    try {
                        actions.launchRom(selectedRom)
                    } catch (e: Exception) {
                        android.util.Log.e("MultiplayerLobby", "Error launching ROM", e)
                        Toast.makeText(context, context.getString(R.string.phantom_peer_rom_invalid), Toast.LENGTH_SHORT).show()
                    }
                } else {
                    dialog = LobbyDialog.PICK_GAME
                }
            }
            null -> if (selectedRom != null) actions.launchRom(selectedRom) else if (bios) actions.launchFirmware()
        }
    }

    val isOnlineSession = activeOnlineCode != null
    val canStart = host && !inGame && (gbaHostGame != null || (connected >= 2 && (isOnlineSession || info?.play == MultiplayerRoom.Play.CHAT || info?.game != null || localRom != null)))
    fun start() {
        val g = gbaHostGame
        if (host && g != null) {
            onLaunchGbaHost(g)
            return
        }
        if (!canStart) return
        viewModel.start()
        openHost()
    }

    LaunchedEffect(host) {
        if (!host) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.starts.collect { startInfo ->
                    if (startInfo.play == MultiplayerRoom.Play.DOWNLOAD || startInfo.play == MultiplayerRoom.Play.CHAT) {
                        openGuest(startInfo)
                    }
                }
            }
        }
    }
    LaunchedEffect(pad, canStart, info) {
        pad.collect {
            when (it) {
                KeyEvent.KEYCODE_BUTTON_X -> if (host) onEdit()
                KeyEvent.KEYCODE_BUTTON_Y -> if (host) dialog = LobbyDialog.DETAILS
                KeyEvent.KEYCODE_BUTTON_START -> if (host) start() else openGuest(info)
                KeyEvent.KEYCODE_BUTTON_SELECT -> onProfile()
            }
        }
    }
    BackHandler(enabled = dialog == LobbyDialog.NONE) { dialog = LobbyDialog.CLOSE }

    val joiningApp = viewModel.joining.collectAsState().value?.app.orEmpty()
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalMultiplayerInteractive provides (dialog == LobbyDialog.NONE)) {
        Column(Modifier.fillMaxSize()) {
            MultiplayerHeader(stringResource(R.string.mp_room_of, hostName), onBack = { dialog = LobbyDialog.CLOSE }, tags = {
                val tagText = if (activeOnlineCode != null) stringResource(R.string.mp_tag_online)
                    else stringResource(if (info?.direct == true || MultiplayerDirectNetwork.current != null) R.string.mp_tag_direct else R.string.mp_tag_wifi)
                Tag(tagText, TagKind.GOOD)
                if (!host) AppBadge(info?.app ?: joiningApp)
                if (inGame) Tag(stringResource(R.string.mp_tag_in_game), TagKind.HOST)
                Box {
                    Pressable(onClick = { diagMenu = true }, modifier = Modifier.size(44.dp), shape = CircleShape, background = Color.Transparent, border = null, label = stringResource(R.string.mp_diagnostics)) {
                        Icon(Icons.Filled.MoreVert, null, tint = colors.text2, modifier = Modifier.align(Alignment.Center).size(22.dp))
                    }
                    DropdownMenu(expanded = diagMenu, onDismissRequest = { diagMenu = false }) {
                        DropdownMenuItem(onClick = { diagMenu = false; dialog = LobbyDialog.DIAGNOSTICS }) {
                            Text(stringResource(R.string.mp_diagnostics), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 14.sp)
                        }
                    }
                }
            }) {
                Mono(stringResource(R.string.mp_players_of, connected, info?.maximum ?: 16), color = colors.text2, size = 11.sp, spacing = 1.sp)
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val notice = when {
                    interrupted -> stringResource(R.string.multiplayer_interrupted_message)
                    closed -> stringResource(R.string.mp_host_closed)
                    duplicate -> stringResource(R.string.mp_duplicate, profile.nickname)
                    failure is MultiplayerViewModel.Failure.Message -> stringResource((failure as MultiplayerViewModel.Failure.Message).text)
                    else -> null
                }
                if (notice != null) {
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(colors.gold.copy(alpha = 0.12f))
                            .border(2.dp, colors.gold.copy(alpha = 0.55f), RoundedCornerShape(10.dp)).padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Mono(stringResource(if (duplicate && !interrupted && !closed) R.string.mp_notice_name else R.string.mp_notice), color = colors.goldText,
                            spacing = 1.sp)
                        Text(notice, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 17.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        when {
                            interrupted || closed -> NoticeButton(stringResource(R.string.mp_leave)) { viewModel.leave { if (it) onClosed() } }
                            duplicate -> NoticeButton(stringResource(R.string.mp_change_name), onProfile)
                            else -> Unit
                        }
                    }
                }
                SeatsPanel(seats, info?.maximum ?: 16, if (wide) 5 else 4, Modifier.fillMaxWidth().weight(1f), wide = wide, waiting = connected < 2 && !inGame)
                Row(Modifier.height(74.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (host) {
                        @Suppress("DEPRECATION")
                        val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
                        val displayCode = activeOnlineCode ?: info?.code.orEmpty()
                        CodeCard(
                            code = displayCode,
                            modifier = Modifier.width(if (activeOnlineCode != null) 298.dp else 258.dp).fillMaxHeight(),
                            onlineCode = activeOnlineCode,
                            onCopyCode = {
                                if (displayCode.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    clipboardManager.setText(AnnotatedString(displayCode))
                                    Toast.makeText(context, context.getString(R.string.mp_code_copied_toast), Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        GameCard(
                            info = info,
                            rom = localRom,
                            subtitle = info?.let {
                                stringResource(R.string.mp_game_change, stringResource(when (it.play) {
                                    MultiplayerRoom.Play.ROM -> R.string.mp_play_rom
                                    MultiplayerRoom.Play.CROSS_TITLE -> R.string.mp_play_cross_title
                                    MultiplayerRoom.Play.DOWNLOAD -> R.string.mp_play_download
                                    MultiplayerRoom.Play.CHAT -> R.string.mp_play_chat
                                }))
                            }.orEmpty(),
                            good = false,
                            onClick = onEdit,
                            onPickGame = { dialog = LobbyDialog.PICK_GAME },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            gbaTitle = guestSelectedGba?.title,
                        )
                    } else {
                        val (subtitle, good) = when {
                            info == null -> stringResource(R.string.mp_waiting_host, hostName) to false
                            info.play == MultiplayerRoom.Play.CHAT -> stringResource(if (bios) R.string.mp_chat_guest else R.string.mp_bios_needed) to bios
                            info.play == MultiplayerRoom.Play.DOWNLOAD -> stringResource(if (bios) R.string.mp_download_guest else R.string.mp_bios_needed) to bios
                            MultiplayerSession.active || connected >= 2 -> stringResource(R.string.mp_connected_open_any) to true
                            else -> stringResource(R.string.mp_waiting_host, hostName) to false
                        }
                        GameCard(
                            info = info,
                            rom = localRom,
                            subtitle = subtitle,
                            good = good,
                            onClick = {
                                val selectedRom = guestSelectedRom ?: localRom
                                if (selectedRom != null) {
                                    openGuest(info)
                                } else if (guestSelectedGba == null) {
                                    dialog = LobbyDialog.PICK_GAME
                                }
                            },
                            onPickGame = { dialog = LobbyDialog.PICK_GAME },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            action = stringResource(R.string.mp_launch_game),
                            focus = primary,
                            gbaTitle = guestSelectedGba?.title,
                        )
                    }
                }
            }
            if (host) {
                MultiplayerFooter {
                    Grow()
                    PillButton(
                        text = if (canStart) stringResource(R.string.mp_start, connected) else stringResource(R.string.mp_waiting),
                        onClick = { start() },
                        enabled = canStart,
                        key = "START",
                        modifier = Modifier.focusRequester(primary),
                    )
                }
            } else {
                MultiplayerFooter {
                    Grow()
                    Mono(stringResource(R.string.mp_pause_warning).uppercase(), size = 11.sp, spacing = 0.5.sp)
                }
            }
        }
        }
        AnimatedVisibility(toast != null, enter = slideInVertically(tween(180)) { -it } + fadeIn(tween(180)), exit = slideOutVertically(tween(150)) { -it } + fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)) {
            val value = toast ?: lastToast ?: return@AnimatedVisibility
            Row(
                Modifier.widthIn(max = 560.dp).shadow(14.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp)).background(colors.surface2)
                    .border(2.dp, if (value.good) colors.green else colors.red, RoundedCornerShape(30.dp))
                    .padding(start = 6.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MultiplayerAvatar(value.profile, 40.dp)
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(value.title, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    if (value.message.isNotEmpty()) Mono("«${value.message}»", color = colors.text2, size = 11.sp, spacing = 0.sp)
                }
            }
        }
        when (dialog) {
            LobbyDialog.CLOSE -> ConfirmOverlay(
                title = stringResource(if (host) R.string.mp_close_title else R.string.mp_leave_title),
                body = stringResource(if (host) R.string.mp_close_body else R.string.mp_leave_body),
                actions = listOf(
                    stringResource(if (host) R.string.mp_close_room else R.string.mp_leave) to {
                        dialog = LobbyDialog.NONE
                        viewModel.leave { if (it) onClosed() }
                    },
                    stringResource(R.string.mp_keep_open) to actions.exit,
                    stringResource(R.string.mp_stay) to { dialog = LobbyDialog.NONE },
                ),
                onDismiss = { dialog = LobbyDialog.NONE },
            )
            LobbyDialog.DETAILS -> DetailsOverlay(info) { dialog = LobbyDialog.NONE }
            LobbyDialog.DIAGNOSTICS -> DiagnosticsOverlay(
                context = context,
                romName = localRom?.name,
                role = if (host) "Host" else "Guest",
                onDismiss = { dialog = LobbyDialog.NONE }
            )
            LobbyDialog.PICK_GAME -> GamePickerOverlay(
                roms = (roms + dsGames).distinctBy { it.uri.toString() },
                onSelect = { selected: Rom ->
                    guestSelectedGba = null
                    guestSelectedRom = selected
                    localRom = selected
                    dialog = LobbyDialog.NONE
                    if (inGame || info?.play == MultiplayerRoom.Play.CROSS_TITLE) {
                        try {
                            actions.launchRom(selected)
                        } catch (e: Exception) {
                            android.util.Log.e("MultiplayerLobby", "Error launching selected ROM", e)
                            Toast.makeText(context, context.getString(R.string.phantom_peer_rom_invalid), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { dialog = LobbyDialog.NONE },
                gbaGames = gbaGames,
                onSelectGba = { g ->
                    guestSelectedGba = g
                    guestSelectedRom = null
                    localRom = null
                    dialog = LobbyDialog.NONE
                },
                onSelectNone = {
                    guestSelectedGba = null
                    guestSelectedRom = null
                    localRom = null
                    dialog = LobbyDialog.NONE
                },
                onEditCoverRom = { coverEditRom = it },
                onEditCoverGba = { coverEditGba = it },
                coverRevision = effectiveCoverRevision,
                showEditIcon = false,
            )
            LobbyDialog.NONE -> Unit
        }
        coverEditRom?.let { rom ->
            CoverEditorDialog(
                title = romDisplayName(rom),
                initial = CoverSpecStore.load(context, rom.uri.toString()),
                defaultPresetId = "solid_minimal",
                onDismiss = { coverEditRom = null },
                onSave = { spec ->
                    CoverSpecStore.save(context, rom.uri.toString(), spec)
                    pickerCoverRevision++
                    coverEditRom = null
                }
            )
        }
        coverEditGba?.let { g ->
            CoverEditorDialog(
                title = g.title,
                initial = CoverSpecStore.load(context, g.uri),
                defaultPresetId = "pokeball",
                onDismiss = { coverEditGba = null },
                onSave = { spec ->
                    CoverSpecStore.save(context, g.uri, spec)
                    pickerCoverRevision++
                    coverEditGba = null
                }
            )
        }
        if (busy) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.red)
        }
    }
}

@Composable
private fun NoticeButton(text: String, onClick: () -> Unit) {
    val colors = watermelon
    Pressable(onClick = onClick, modifier = Modifier.height(36.dp), shape = RoundedCornerShape(10.dp), background = colors.text.copy(alpha = 0.08f), border = null) {
        Text(text, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp))
    }
}

@Composable
private fun SeatsPanel(
    seats: List<MultiplayerViewModel.Seat>,
    maximum: Int,
    columns: Int,
    modifier: Modifier,
    wide: Boolean,
    waiting: Boolean,
) {
    val colors = watermelon
    var rosterExpanded by remember { mutableStateOf(false) }
    val free = seats.count { it.status != 4 } < maximum
    Box(modifier.panel(colors)) {
        if (wide) {
            Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadarSeats(seats, columns, waiting, free, Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.width(1.dp).fillMaxHeight().background(colors.line))
                RosterList(seats, Modifier.width(240.dp).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RadarSeats(seats, columns, waiting, free, Modifier.fillMaxWidth().weight(1f))
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
                Pressable(onClick = { rosterExpanded = !rosterExpanded }, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(10.dp), background = tileColor(colors, false, false), border = null) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Mono(stringResource(R.string.mp_players), color = colors.text2, size = 11.sp, spacing = 1.sp)
                        Grow()
                        Icon(if (rosterExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = colors.text2, modifier = Modifier.size(20.dp))
                    }
                }
                if (rosterExpanded) RosterList(seats, Modifier.fillMaxWidth().heightIn(max = 120.dp))
            }
        }
    }
}

@Composable
private fun RadarSeats(seats: List<MultiplayerViewModel.Seat>, columns: Int, waiting: Boolean, free: Boolean, modifier: Modifier) {
    val colors = watermelon
    BoxWithConstraints(modifier.clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        val radar = rememberInfiniteTransition(label = "radar")
        val wave by radar.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart), label = "wave")
        Canvas(Modifier.matchParentSize()) {
            val maxR = min(size.width, size.height) / 2f
            val minR = 18.dp.toPx()
            listOf(wave, (wave + 0.5f) % 1f).forEach { phase ->
                drawCircle(colors.green.copy(alpha = (if (waiting) 0.5f else 0.18f) * (1f - phase)), minR + phase * (maxR - minR), center = center, style = Stroke(2.dp.toPx()))
            }
        }
        val hostSeat = seats.firstOrNull { it.host } ?: seats.firstOrNull { it.local } ?: seats.firstOrNull()
        val orbitSeats = if (hostSeat == null) emptyList() else seats.filter { it.key != hostSeat.key }
        val ring = if (maxHeight < 170.dp) 72.dp else 84.dp
        val orbitRing = if (maxHeight < 170.dp) 60.dp else 68.dp
        val slot = (maxWidth - 16.dp) / columns
        val orbitR = minOf(maxWidth / 2 - slot / 2, maxHeight / 2 - (orbitRing / 2 + 58.dp)).coerceAtLeast(44.dp)
        if (hostSeat != null) {
            Box(Modifier.align(Alignment.Center).offset(y = 26.dp)) { SeatView(hostSeat, ring, Modifier.width(slot)) }
        }
        val orbitTotal = minOf(orbitSeats.size + if (free) 1 else 0, 7)
        for (i in 0 until orbitTotal) {
            val angle = (-90.0 + i * 360.0 / maxOf(orbitTotal, 1)) * (Math.PI / 180.0)
            val ox = orbitR * kotlin.math.cos(angle).toFloat()
            val oy = orbitR * kotlin.math.sin(angle).toFloat()
            Box(
                Modifier.align(Alignment.Center)
                    .offset(x = ox, y = oy)
                    .width(slot),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.offset(y = 26.dp)) {
                    if (i < orbitSeats.size) SeatView(orbitSeats[i], orbitRing, Modifier.width(slot))
                    else FreeSeat(orbitRing, Modifier.width(slot))
                }
            }
        }
    }
}

@Composable
private fun RosterList(seats: List<MultiplayerViewModel.Seat>, modifier: Modifier) {
    val colors = watermelon
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        seats.forEach { seat ->
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MultiplayerAvatar(seat.profile, 32.dp)
                Text(seat.profile.nickname, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                when {
                    seat.status == 4 -> Tag(stringResource(R.string.mp_tag_left), TagKind.BAD)
                    seat.status == 3 -> Tag(stringResource(R.string.mp_tag_connecting), TagKind.NEUTRAL)
                    seat.host -> Tag(stringResource(R.string.mp_tag_host), TagKind.HOST)
                    seat.local -> Tag(stringResource(R.string.mp_tag_you), TagKind.GOOD)
                    else -> Tag(stringResource(R.string.mp_tag_ping, seat.ping), TagKind.GOOD)
                }
            }
        }
    }
}

@Composable
private fun SeatView(seat: MultiplayerViewModel.Seat, ring: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val colors = watermelon
    val haptic = LocalHapticFeedback.current
    val connecting = seat.status == 3
    val gone = seat.status == 4
    val transition = rememberInfiniteTransition(label = "seat")
    val breathe by transition.animateFloat(0.45f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "breathe")
    val pop = remember(seat.key) { Animatable(0.2f) }
    val burst = remember(seat.key) { Animatable(1f) }
    LaunchedEffect(seat.key, seat.status == 1 || seat.status == 2) {
        if (pop.value >= 1f) pop.snapTo(0.75f)
        launch { pop.animateTo(1f, tween(160)) }
        if (seat.status == 1 || seat.status == 2) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(500))
        }
    }
    val tone = when {
        gone || connecting -> colors.text3
        seat.host -> colors.red
        else -> colors.green
    }
    Column(modifier.graphicsLayer {
        scaleX = pop.value
        scaleY = pop.value
    }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(ring).drawBehind {
                if (burst.value < 1f) drawCircle(colors.green.copy(alpha = 1f - burst.value), size.minDimension / 2 * (1f + burst.value * 0.6f),
                    style = Stroke(4.dp.toPx()))
            }.alpha(if (gone) 0.35f else if (connecting) breathe else 1f).clip(CircleShape).border(4.dp, tone, CircleShape).padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            MultiplayerAvatar(seat.profile, ring - 16.dp)
        }
        Text(seat.profile.nickname, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 15.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        when {
            gone -> Tag(stringResource(R.string.mp_tag_left), TagKind.BAD)
            connecting -> Tag(stringResource(R.string.mp_tag_connecting), TagKind.NEUTRAL)
            seat.host -> Tag(stringResource(R.string.mp_tag_host), TagKind.HOST)
            seat.local -> Tag(stringResource(R.string.mp_tag_you), TagKind.GOOD)
            else -> Tag(stringResource(R.string.mp_tag_ping, seat.ping), TagKind.GOOD)
        }
    }
}

@Composable
private fun FreeSeat(ring: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val colors = watermelon
    val transition = rememberInfiniteTransition(label = "free")
    val breathe by transition.animateFloat(0.45f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Reverse), label = "breathe")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(ring).alpha(breathe).drawBehind {
                val width = 3.dp.toPx()
                drawCircle(colors.text3, size.minDimension / 2 - width / 2,
                    style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx()))))
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, null, tint = colors.text3, modifier = Modifier.size(26.dp))
        }
        Text(stringResource(R.string.mp_free), color = colors.text3, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Mono(stringResource(R.string.mp_tag_waiting), size = 10.sp, spacing = 1.sp, modifier = Modifier.padding(vertical = 4.dp))
    }
}

@Composable
private fun CodeCard(code: String, modifier: Modifier, onlineCode: String? = null, onCopyCode: (() -> Unit)? = null) {
    val colors = watermelon
    val displayCode = onlineCode?.ifEmpty { null } ?: code
    val isOnline = onlineCode != null
    val boxCount = if (isOnline) 6 else 4
    val boxWidth = if (isOnline) 26.dp else 34.dp
    val boxHeight = if (isOnline) 42.dp else 48.dp
    val fontSize = if (isOnline) 17.sp else 22.sp
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(tileColor(colors, false, false))
            .let { if (onCopyCode != null) it.clickable { onCopyCode() } else it }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f).widthIn(min = 56.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Mono(if (isOnline) stringResource(R.string.mp_online_code_label) else stringResource(R.string.mp_code_label), size = 10.sp, spacing = 0.5.sp)
            Mono(stringResource(R.string.mp_code_for).uppercase(), size = 10.sp, spacing = 0.5.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            displayCode.padEnd(boxCount).take(boxCount).forEach { char ->
                Box(Modifier.size(width = boxWidth, height = boxHeight).clip(RoundedCornerShape(8.dp)).background(colors.surface2)
                    .border(1.dp, colors.text.copy(alpha = 0.13f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Text(char.toString(), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = fontSize)
                }
            }
            if (onCopyCode != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.mp_copy_code),
                    tint = colors.text2,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun GameCard(
    info: MultiplayerRoom.Info?,
    rom: Rom?,
    subtitle: String,
    good: Boolean,
    onClick: () -> Unit,
    onPickGame: () -> Unit,
    modifier: Modifier,
    action: String? = null,
    focus: FocusRequester? = null,
    gbaTitle: String? = null,
) {
    val colors = watermelon
    val chat = info?.play == MultiplayerRoom.Play.CHAT
    val title = when {
        chat -> stringResource(R.string.mp_play_chat)
        rom != null -> rom.config.customName ?: rom.name
        gbaTitle != null -> gbaTitle
        info?.game != null -> info.game.title
        else -> stringResource(R.string.mp_game_pick)
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(10.dp)
    val interactive = LocalMultiplayerInteractive.current
    Row(
        modifier.let { if (focus != null) it.focusRequester(focus) else it }.clip(shape).background(tileColor(colors, focused, action != null))
            .border(2.dp, if (focused || action != null) colors.red else Color.Transparent, shape)
            .focusProperties { canFocus = interactive }
            .clickable(interactionSource = interaction, indication = null, enabled = interactive, onClick = onPickGame)
            .padding(start = 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GameArt(if (chat) null else rom, title, Modifier.size(60.dp, 53.dp).clip(RoundedCornerShape(6.dp)), initials = 18.sp)
        Column(Modifier.weight(1f).clickable(interactionSource = interaction, indication = null, enabled = interactive, onClick = onPickGame), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = colors.text, fontFamily = SpaceGrotesk, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Mono((if (good) "✓ " else "") + subtitle.uppercase(), color = if (good) colors.goodText else colors.text2, size = 9.5.sp, spacing = 0.5.sp, lines = 3)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Pressable(
                onClick = onPickGame,
                shape = RoundedCornerShape(20.dp),
                background = colors.surface2,
                border = colors.text.copy(alpha = 0.2f),
                modifier = Modifier.height(40.dp).widthIn(min = 96.dp).padding(horizontal = 14.dp),
            ) {
                Text(
                    stringResource(R.string.mp_change_game_btn),
                    color = colors.text,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                    lineHeight = 16.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (action != null) {
                Pressable(
                    onClick = onClick,
                    shape = RoundedCornerShape(18.dp),
                    background = colors.red,
                    border = null,
                    modifier = Modifier.height(36.dp).padding(horizontal = 12.dp),
                ) {
                    Text(action, color = Color.White, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsOverlay(
    context: Context,
    romName: String?,
    role: String,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val focus = remember { FocusRequester() }
    val reportText = remember { MultiplayerDiagnostics.generateReport(context, romName) }
    val scrollState = rememberScrollState()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 640.dp).heightIn(max = 520.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.mp_diagnostics_title), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.surface2).padding(12.dp)
                .verticalScroll(scrollState)
        ) {
            Text(reportText, color = colors.text, fontFamily = WatermelonMono, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pressable(
                onClick = {
                    clipboardManager.setText(AnnotatedString(reportText))
                    Toast.makeText(context, context.getString(R.string.mp_report_copied), Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.weight(1f).height(44.dp).focusRequester(focus),
                background = colors.surface2,
                border = null,
            ) {
                Text(stringResource(R.string.mp_copy_report), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Pressable(
                onClick = {
                    val file = MultiplayerDiagnostics.saveReport(context, role, reportText)
                    if (file != null) {
                        Toast.makeText(context, context.getString(R.string.mp_report_saved, file.name), Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier.weight(1f).height(44.dp),
                background = colors.red,
                border = null,
            ) {
                Text(stringResource(R.string.mp_export_report), color = Color.White, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun DetailsOverlay(info: MultiplayerRoom.Info?, onDismiss: () -> Unit) {
    val colors = watermelon
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 540.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 2.dp)) {
            Text(stringResource(R.string.mp_details), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 21.sp,
                letterSpacing = (-0.3).sp, modifier = Modifier.weight(1f))
            Mono(stringResource(R.string.mp_net_direct).uppercase())
        }
        if (info?.code?.isNotEmpty() == true) CredentialRow(stringResource(R.string.mp_code_label), info.code, code = true)
        if (info?.network?.isNotEmpty() == true) CredentialRow(stringResource(R.string.mp_network), info.network)
        MenuTile(onDismiss, Modifier.fillMaxWidth().height(48.dp).focusRequester(focus)) {
            TileTitle(stringResource(R.string.mp_back_room), Modifier.weight(1f))
        }
    }
}

private fun checkCrossTitleCompatibility(context: Context, hostGame: MultiplayerRoom.Game?, guestRom: Rom?): Pair<String, Boolean> {
    if (guestRom == null) return context.getString(R.string.mp_missing_game) to false
    if (hostGame == null) return (guestRom.config.customName ?: guestRom.name) to true

    val hostCode = hostGame.code.uppercase()
    val guestCode = (guestRom.cartridge?.gameCode ?: "").uppercase()

    fun isGen4(code: String) = code.startsWith("ADA") || code.startsWith("APA") || code.startsWith("CPU") || code.startsWith("IPG") || code.startsWith("IPK")
    fun isGen5(code: String) = code.startsWith("IRB") || code.startsWith("IRA") || code.startsWith("IRE") || code.startsWith("IRD")

    val isSameGen = (isGen4(hostCode) && isGen4(guestCode)) || (isGen5(hostCode) && isGen5(guestCode)) || (hostCode == guestCode)

    return if (isSameGen) {
        context.getString(R.string.mp_have_game, hostGame.title) to true
    } else {
        context.getString(R.string.mp_cross_title_warning) to true
    }
}

@Composable
internal fun GamePickerOverlay(
    roms: List<Rom>,
    onSelect: (Rom) -> Unit,
    onDismiss: () -> Unit,
    gbaGames: List<GbaGameRef> = emptyList(),
    onSelectGba: ((GbaGameRef) -> Unit)? = null,
    onSelectNone: (() -> Unit)? = null,
    onEditCoverRom: ((Rom) -> Unit)? = null,
    onEditCoverGba: ((GbaGameRef) -> Unit)? = null,
    coverRevision: Int = 0,
    showEditIcon: Boolean = true,
) {
    val colors = watermelon
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 580.dp).heightIn(max = 560.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            Text(stringResource(R.string.mp_pick_guest_game), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 21.sp,
                letterSpacing = (-0.3).sp, modifier = Modifier.weight(1f))
        }
        if (onSelectNone != null) {
            MenuTile(onSelectNone, Modifier.fillMaxWidth().height(48.dp)) {
                TileTitle(stringResource(R.string.mp_no_game_selected), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
        }
        val isEmpty = roms.isEmpty() && gbaGames.isEmpty()
        if (isEmpty) {
            Text(
                stringResource(R.string.mp_no_games),
                color = colors.text2,
                fontSize = 15.sp,
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(vertical = 24.dp),
            )
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val total = roms.size + if (onSelectGba != null) gbaGames.size else 0
                val tileWidth = (maxWidth - 20.dp) / 3
                val tileHeight = tileWidth / DsBoxArtAspectRatio + 36.dp
                val rows = ((total + 2) / 3).coerceAtLeast(1)
                val gridHeight = minOf(tileHeight * rows + 10.dp * (rows - 1), 400.dp)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().height(gridHeight),
                ) {
                    items(roms, key = { it.uri.toString() }) { item ->
                        val name = romDisplayName(item)
                        val spec = remember(item.uri.toString(), coverRevision) { CoverSpecStore.load(context, item.uri.toString()) }
                        val resolved = GameIdResolver.resolve(item.name, item.innerExtension)
                        val agbaApp = remember { context.app }
                        val coverFile = remember(resolved.gameId, coverRevision) { agbaApp.library.coverFile(resolved.gameId) }
                        val coverBitmap by produceState<Bitmap?>(null, resolved.gameId, coverRevision) {
                            value = if (coverFile.exists()) withContext(Dispatchers.IO) { agbaApp.library.loadCover(resolved.gameId, 300) } else null
                        }
                        val dsIconBitmap by produceState<Bitmap?>(null, item.uri) {
                            value = if (item.core == CoreId.DS) withContext(Dispatchers.IO) { DsRomIconExtractor.getRomIcon(context, item.uri) } else null
                        }
                        Pressable(
                            onClick = { onSelect(item) },
                            modifier = Modifier.fillMaxWidth(),
                            label = name,
                        ) {
                            Column(Modifier.fillMaxWidth().padding(6.dp)) {
                                Box(Modifier.fillMaxWidth().aspectRatio(DsBoxArtAspectRatio).clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                    val bmp = coverBitmap
                                    val dsBmp = dsIconBitmap
                                    val tplId = when {
                                        name.contains("Platinum", true) -> "pokeball_platinum"
                                        name.contains("HeartGold", true) -> "pokeball_heartgold"
                                        name.contains("SoulSilver", true) -> "pokeball_soulsilver"
                                        item.core == CoreId.DS -> "pokeball_ds"
                                        else -> "pixel_pokeball"
                                    }
                                    val effectiveSpec = spec ?: CoverSpec(
                                        templateId = tplId,
                                        pixels = null,
                                        palette = builtinPixelTemplate(tplId).palette,
                                        background = "solid",
                                        bg1 = 0xFF1E1D24L,
                                        bg2 = 0xFF38BDF8L,
                                        offsetX = 0f,
                                        offsetY = 0f,
                                        scale = 1f,
                                        label = null
                                    )
                                    if (spec != null) {
                                        CoverSpecArt(spec, Modifier.fillMaxSize())
                                    } else if (bmp != null) {
                                        Image(bitmap = bmp.asImageBitmap(), contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    } else if (dsBmp != null) {
                                        Image(bitmap = dsBmp.asImageBitmap(), contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.None)
                                    } else {
                                        CoverSpecArt(effectiveSpec, Modifier.fillMaxSize())
                                    }
                                    if (showEditIcon && onEditCoverRom != null) {
                                        Box(
                                            Modifier.align(Alignment.TopEnd).padding(4.dp).size(30.dp)
                                                .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                                                .clickable { onEditCoverRom(item) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit cover", tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(name, color = colors.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (onSelectGba != null) {
                        items(gbaGames, key = { "gba-" + it.uri }) { item ->
                            val name = item.title
                            val spec = remember(item.uri, coverRevision) { CoverSpecStore.load(context, item.uri) }
                            val coverBitmap by produceState<Bitmap?>(null, item.coverPath, coverRevision) {
                                value = item.coverPath?.let { path ->
                                    withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }
                                }
                            }
                            Pressable(
                                onClick = { onSelectGba(item) },
                                modifier = Modifier.fillMaxWidth(),
                                label = name,
                            ) {
                                Column(Modifier.fillMaxWidth().padding(6.dp)) {
                                    Box(Modifier.fillMaxWidth().aspectRatio(DsBoxArtAspectRatio).clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                        val bmp = coverBitmap
                                        val effectiveSpec = spec ?: CoverSpec(
                                            templateId = "pixel_pokeball",
                                            pixels = null,
                                            palette = builtinPixelTemplate("pixel_pokeball").palette,
                                            background = "solid",
                                            bg1 = 0xFF1E1D24L,
                                            bg2 = 0xFF38BDF8L,
                                            offsetX = 0f,
                                            offsetY = 0f,
                                            scale = 1f,
                                            label = null
                                        )
                                        if (spec != null) {
                                            CoverSpecArt(spec, Modifier.fillMaxSize())
                                        } else if (bmp != null) {
                                            Image(bitmap = bmp.asImageBitmap(), contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        } else {
                                            CoverSpecArt(effectiveSpec, Modifier.fillMaxSize())
                                        }
                                        if (showEditIcon && onEditCoverGba != null) {
                                            Box(
                                                Modifier.align(Alignment.TopEnd).padding(4.dp).size(30.dp)
                                                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                                                    .clickable { onEditCoverGba(item) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit cover", tint = Color.White, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(name, color = colors.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        MenuTile(onDismiss, Modifier.fillMaxWidth().height(48.dp).focusRequester(focus)) {
            TileTitle(stringResource(R.string.cancel), Modifier.weight(1f))
        }
    }
}

@Composable
fun CredentialRow(label: String, value: String, code: Boolean = false, small: Boolean = false) {
    val colors = watermelon
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp)).background(tileColor(colors, false, false))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Mono(label.uppercase(), Modifier.width(92.dp))
        if (code) Text(value, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = 4.sp)
        else Mono(value, color = colors.text, size = if (small) 15.sp else 18.sp, spacing = if (small) 0.sp else 1.sp,
            weight = if (small) FontWeight.Normal else FontWeight.Bold, lines = 2)
    }
}

@Composable
fun MultiplayerConnecting(viewModel: MultiplayerViewModel, onCancel: () -> Unit) {
    val colors = watermelon
    val room by viewModel.joining.collectAsState()
    val step by viewModel.joinStep.collectAsState()
    val profile by viewModel.profile.collectAsState()
    val library by viewModel.roms.collectAsState()
    val target = room ?: return
    BackHandler { viewModel.cancelJoin(onCancel) }
    val transition = rememberInfiniteTransition(label = "dots")
    val phase by transition.animateFloat(0f, 4f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val steps = buildList {
        add(Triple(stringResource(R.string.mp_found), roomMeta(target).first, 0))
        add(Triple(stringResource(R.string.mp_joining_network, target.host.nickname), stringResource(R.string.mp_joining_network_sub), 1))
        add(Triple(stringResource(R.string.mp_entering_room), target.target.network, 2))
    }
    val position = steps.indexOfFirst { it.third >= step }.let { if (it < 0) steps.size else it }
    Column(Modifier.fillMaxSize()) {
        MultiplayerHeader(stringResource(R.string.mp_entering, stringResource(R.string.mp_room_of, target.host.nickname)), onBack = null, tags = {
            Tag(stringResource(R.string.mp_tag_direct), TagKind.GOOD)
            AppBadge(target.app)
        }) {
            Mono(stringResource(R.string.mp_step_of, (position + 1).coerceAtMost(steps.size), steps.size), size = 11.sp, spacing = 1.sp)
        }
        Row(Modifier.weight(1f).fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.width(236.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GameArt(matchRom(library.asSequence(), target.game), roomTitle(target),
                    Modifier.fillMaxWidth().aspectRatio(DsBoxArtAspectRatio).clip(RoundedCornerShape(12.dp))
                        .border(1.dp, colors.text.copy(alpha = 0.13f), RoundedCornerShape(12.dp)), initials = 54.sp)
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MultiplayerAvatar(profile, 48.dp)
                        Mono(stringResource(R.string.mp_you).uppercase(), color = colors.text2, size = 10.sp, spacing = 1.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (0 until 4).forEach { index ->
                            val distance = ((phase - index).let { if (it < 0) it + 4 else it }).coerceIn(0f, 2f)
                            Box(Modifier.size(8.dp).alpha(1f - distance * 0.4f).clip(CircleShape).background(colors.green))
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MultiplayerAvatar(target.host, 48.dp)
                        Mono(stringResource(R.string.mp_tag_host), color = colors.text2, size = 10.sp, spacing = 1.sp)
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                steps.forEachIndexed { index, (title, meta, _) ->
                    ProgressStep(title, meta.uppercase(), done = index < position, active = index == position)
                }
            }
        }
        MultiplayerFooter {
            Hint("B", stringResource(R.string.mp_cancel))
        }
    }
}

@Composable
private fun ProgressStep(title: String, meta: String, done: Boolean, active: Boolean) {
    val colors = watermelon
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).alpha(if (done || active) 1f else 0.55f).clip(shape).background(tileColor(colors, false, active))
            .border(2.dp, if (active) colors.red else Color.Transparent, shape).padding(start = 11.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(20.dp).clip(RoundedCornerShape(2.dp)).background(if (active) colors.red else Color.Transparent))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            when {
                done -> Box(Modifier.size(26.dp).clip(CircleShape).background(colors.green), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Check, null, tint = Color(0xFF141317), modifier = Modifier.size(16.dp))
                }
                active -> CircularProgressIndicator(Modifier.size(24.dp), color = colors.red, strokeWidth = 3.dp, backgroundColor = colors.red.copy(alpha = 0.25f))
                else -> Box(Modifier.size(26.dp).border(2.dp, colors.text.copy(alpha = 0.22f), CircleShape))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Mono(meta, spacing = 0.5.sp, lines = 2)
        }
    }
}

@Composable
fun MultiplayerDirectFail(
    viewModel: MultiplayerViewModel,
    pad: SharedFlow<Int>,
    onRetry: (MultiplayerViewModel.Nearby) -> Unit,
    onOpenWifi: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = watermelon
    val failure by viewModel.failure.collectAsState()
    val room = (failure as? MultiplayerViewModel.Failure.Direct)?.room ?: viewModel.joining.collectAsState().value
    val focus = remember { FocusRequester() }
    BackHandler { onBack() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(pad) { pad.collect { if (it == KeyEvent.KEYCODE_BUTTON_Y) onOpenWifi() } }
    if (room == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    Column(Modifier.fillMaxSize()) {
        MultiplayerHeader(stringResource(R.string.mp_fail_title), onBack = onBack) {
            Tag(stringResource(R.string.mp_tag_not_connected), TagKind.HOST)
        }
        Row(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.width(262.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 2.dp)) {
                    MultiplayerAvatar(room.host, 40.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.mp_room_of, room.host.nickname), color = colors.text, fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Mono(listOfNotNull(room.code.takeIf { it.isNotEmpty() }?.let { "${stringResource(R.string.mp_code_label)} $it" },
                            stringResource(R.string.mp_tag_direct)).joinToString(" · "), spacing = 0.5.sp)
                    }
                }
                MenuTile({ onRetry(room) }, Modifier.fillMaxWidth().height(50.dp).focusRequester(focus)) {
                    TileTitle(stringResource(R.string.mp_retry), Modifier.weight(1f), size = 15.sp)
                }
                MenuTile(onOpenWifi, Modifier.fillMaxWidth().height(50.dp)) {
                    TileTitle(stringResource(R.string.mp_open_wifi), Modifier.weight(1f), size = 15.sp)
                }
                Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        stringResource(R.string.mp_fail_closer, room.host.nickname),
                        stringResource(R.string.mp_fail_wifi),
                    ).forEach { line -> Mono("· " + line.uppercase(), color = colors.text2, spacing = 0.5.sp, lines = 2) }
                }
            }
        }
        MultiplayerFooter {
            Hint("A", stringResource(R.string.mp_hint_choose))
            Hint("Y", stringResource(R.string.mp_wifi_short))
            Grow()
            Hint("B", stringResource(R.string.multiplayer_back))
        }
    }
}
