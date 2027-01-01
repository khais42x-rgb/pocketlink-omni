package me.magnum.melonds.multiplayer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import me.magnum.melonds.ui.romlist.composables.romDisplayName
import android.view.KeyEvent
import android.os.Build
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.ui.common.WatermelonMark
import me.magnum.melonds.ui.theme.SpaceGrotesk
import me.magnum.melonds.ui.theme.watermelon

private const val PENDING_JOIN_MS = 15_000L

enum class MultiplayerPage { PERMISSION, HUB, CREATE, EDIT, LOBBY, JOIN, CONNECTING, DIRECT_FAIL, PROFILE }

class MultiplayerActions(
    val exit: () -> Unit,
    val launchRom: (Rom) -> Unit,
    val launchFirmware: () -> Unit,
    val openBiosSettings: () -> Unit,
    val openWifiSettings: () -> Unit,
    val requestPermission: (() -> Unit) -> Unit,
    val permissionPrompted: () -> Boolean,
    val markPermissionPrompted: () -> Unit,
)

@Composable
fun MultiplayerScreen(
    viewModel: MultiplayerViewModel,
    pad: SharedFlow<Int>,
    actions: MultiplayerActions,
    pendingJoin: String? = null,
    initialRomUri: String? = null,
    localCreate: Boolean = false,
    preselectGba: GbaGameRef? = null,
    gbaGames: List<GbaGameRef> = emptyList(),
    dsGames: List<Rom> = emptyList(),
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val room by viewModel.room.collectAsState()
    val status by viewModel.status.collectAsState()
    val initial = remember {
        val mode = status.optInt("mode")
        when {
            room != null || MultiplayerSession.active || mode == 1 || mode == 2 -> MultiplayerPage.LOBBY
            localCreate -> MultiplayerPage.CREATE
            pendingJoin == null && viewModel.directSupported && !viewModel.directPermitted() && !actions.permissionPrompted() -> MultiplayerPage.PERMISSION
            else -> MultiplayerPage.HUB
        }
    }
    var page by rememberSaveable { mutableStateOf(initial) }
    var previous by rememberSaveable { mutableStateOf(MultiplayerPage.HUB) }
    fun go(next: MultiplayerPage) {
        previous = page
        page = next
    }

    val localRoms by viewModel.roms.collectAsState()
    val localRom = remember(localRoms, initialRomUri) {
        if (initialRomUri == null) null else {
            localRoms.firstOrNull { it.uri.toString() == initialRomUri }
                ?: localRoms.firstOrNull { it.name == initialRomUri.substringAfterLast('/') }
        }
    }

    val gbaContext = LocalContext.current
    var gbaSelected by remember { mutableStateOf(preselectGba) }
    var generatedGbaCode by remember { mutableStateOf<String?>(null) }
    var pendingGbaHost by remember { mutableStateOf<GbaGameRef?>(null) }
    var gbaRooms by remember { mutableStateOf<List<GbaRoom>>(emptyList()) }
    LaunchedEffect(gbaSelected?.uri) {
        if (gbaSelected == null) { gbaRooms = emptyList(); return@LaunchedEffect }
        while (true) {
            val (h, p) = relayHostPort(gbaContext)
            gbaRooms = GbaRelayPollClient.fetchRooms(h, p)
            delay(5000L)
        }
    }
    val visibleGbaRooms = gbaRooms.filter { it.code != generatedGbaCode }
    fun hostGba(code: String) {
        val g = gbaSelected ?: return
        generatedGbaCode = code
        val (h, p) = relayHostPort(gbaContext)
        writeGbaLink(gbaContext, h, p, code)
        launchGba(gbaContext, g)
    }
    fun joinGba(code: String) {
        val g = gbaSelected ?: return
        val (h, p) = relayHostPort(gbaContext)
        writeGbaLink(gbaContext, h, p, code)
        launchGba(gbaContext, g)
    }

    fun join(nearby: MultiplayerViewModel.Nearby, fallback: MultiplayerPage) {
        if (localRom != null && matchRom(localRoms.asSequence(), nearby.game)?.uri == localRom.uri) {
            return
        }
        go(MultiplayerPage.CONNECTING)
        viewModel.join(nearby) { ok ->
            page = when {
                ok -> MultiplayerPage.LOBBY
                viewModel.failure.value is MultiplayerViewModel.Failure.Direct -> MultiplayerPage.DIRECT_FAIL
                else -> fallback
            }
        }
    }

    var waiting by rememberSaveable { mutableStateOf(pendingJoin) }
    val nearby by viewModel.nearby.collectAsState()

    LaunchedEffect(nearby, waiting, page) {
        val key = waiting ?: return@LaunchedEffect
        if (page != MultiplayerPage.HUB) return@LaunchedEffect
        nearby.firstOrNull { it.key == key }?.let {
            waiting = null
            join(it, MultiplayerPage.HUB)
        }
    }
    LaunchedEffect(waiting) {
        if (waiting != null) {
            delay(PENDING_JOIN_MS)
            waiting = null
        }
    }
    LaunchedEffect(Unit) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.refresh()
            while (true) {
                viewModel.poll()
                delay(1000)
            }
        }
    }
    val searching = page == MultiplayerPage.HUB || page == MultiplayerPage.JOIN
    DisposableEffect(searching, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START && searching && room == null) viewModel.search()
            if (event == Lifecycle.Event.ON_STOP) viewModel.stopSearch()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (searching && room == null && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) viewModel.search()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (searching) viewModel.stopSearch()
        }
    }

    LaunchedEffect(page) { viewModel.page.value = page }
    val covers by viewModel.covers.collectAsState()
    CompositionLocalProvider(LocalGameCovers provides GameCovers(covers, viewModel::requestCover)) {
    BoxWithConstraints(Modifier.fillMaxSize().background(watermelon.bg).statusBarsPadding().navigationBarsPadding()) {
        val wide = maxWidth >= 800.dp && maxWidth / maxHeight > 1.5f
        when (page) {
            MultiplayerPage.PERMISSION -> MultiplayerPermission(
                onContinue = {
                    actions.markPermissionPrompted()
                    actions.requestPermission { go(MultiplayerPage.HUB) }
                },
                onSkip = {
                    actions.markPermissionPrompted()
                    go(MultiplayerPage.HUB)
                },
                onBack = actions.exit,
            )
            MultiplayerPage.HUB -> MultiplayerHub(
                viewModel = viewModel,
                pad = pad,
                initialRomUri = initialRomUri,
                gbaSelected = gbaSelected,
                gbaGames = gbaGames,
                dsGames = dsGames,
                gbaRooms = visibleGbaRooms,
                onGbaSelected = { gbaSelected = it },
                onCreateGba = { hostGba(randomGbaCode()) },
                onCreateGbaLobby = {
                    val g = gbaSelected
                    if (g != null) {
                        pendingGbaHost = g
                        generatedGbaCode = randomGbaCode()
                        val open = {
                            viewModel.host(MultiplayerRoom.Play.CROSS_TITLE, null, 8, true) { ok ->
                                if (ok) go(MultiplayerPage.LOBBY)
                            }
                        }
                        if (viewModel.directSupported && !viewModel.directPermitted()) {
                            actions.requestPermission { if (viewModel.directPermitted()) open() else viewModel.permissionDenied() }
                        } else open()
                    }
                },
                onGbaHost = { hostGba(it) },
                onGbaJoin = { joinGba(it) },
                onCreate = {
                    val open = {
                        viewModel.host(MultiplayerRoom.Play.CROSS_TITLE, null, 8, true) { ok ->
                            if (ok) go(MultiplayerPage.LOBBY)
                        }
                    }
                    if (viewModel.directSupported && !viewModel.directPermitted()) {
                        actions.requestPermission { if (viewModel.directPermitted()) open() else viewModel.permissionDenied() }
                    } else open()
                },
                onCode = { go(MultiplayerPage.JOIN) },
                onProfile = { go(MultiplayerPage.PROFILE) },
                onJoin = { join(it, MultiplayerPage.HUB) },
                onOnlineDone = { go(MultiplayerPage.LOBBY) },
                onBack = actions.exit,
            )
            MultiplayerPage.CREATE -> {
                BackHandler { go(MultiplayerPage.HUB) }
                LaunchedEffect(Unit) {
                    delay(PENDING_JOIN_MS)
                    if (page == MultiplayerPage.CREATE) go(MultiplayerPage.HUB)
                }
                LaunchedEffect(localRom, localRoms.isNotEmpty()) {
                    if (localCreate && initialRomUri != null && localRoms.isEmpty()) return@LaunchedEffect
                    val open = {
                        val play = if (localCreate && localRom != null) MultiplayerRoom.Play.ROM else MultiplayerRoom.Play.CROSS_TITLE
                        val rom = if (localCreate) localRom else null
                        viewModel.host(play, rom, 8, true) { ok ->
                            if (ok) go(MultiplayerPage.LOBBY) else go(MultiplayerPage.HUB)
                        }
                    }
                    if (viewModel.directSupported && !viewModel.directPermitted()) {
                        actions.requestPermission { if (viewModel.directPermitted()) open() else viewModel.permissionDenied() }
                    } else open()
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Pulse()
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.mp_waiting), color = watermelon.text2, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
            }
            MultiplayerPage.EDIT -> MultiplayerCreate(
                viewModel = viewModel,
                wide = wide,
                pad = pad,
                editing = true,
                onBios = actions.openBiosSettings,
                requestPermission = actions.requestPermission,
                onDone = { go(MultiplayerPage.LOBBY) },
                onBack = { page = MultiplayerPage.LOBBY },
            )
            MultiplayerPage.LOBBY -> MultiplayerLobby(
                viewModel = viewModel,
                wide = wide,
                pad = pad,
                actions = actions,
                gbaGames = gbaGames,
                dsGames = dsGames,
                gbaHostGame = pendingGbaHost,
                onLaunchGbaHost = { g ->
                    val (h, p) = relayHostPort(gbaContext)
                    if (generatedGbaCode == null) generatedGbaCode = randomGbaCode()
                    writeGbaLink(gbaContext, h, p, generatedGbaCode!!)
                    pendingGbaHost = null
                    launchGba(gbaContext, g)
                },
                onEdit = { go(MultiplayerPage.EDIT) },
                onProfile = { go(MultiplayerPage.PROFILE) },
                onClosed = { pendingGbaHost = null; page = MultiplayerPage.HUB },
            )
            MultiplayerPage.JOIN -> MultiplayerJoin(
                viewModel = viewModel,
                wide = wide,
                pad = pad,
                onJoin = { join(it, MultiplayerPage.JOIN) },
                onBack = { page = MultiplayerPage.HUB },
            )
            MultiplayerPage.CONNECTING -> MultiplayerConnecting(viewModel = viewModel, onCancel = { page = MultiplayerPage.HUB })
            MultiplayerPage.DIRECT_FAIL -> MultiplayerDirectFail(
                viewModel = viewModel,
                pad = pad,
                onRetry = {
                    viewModel.dismissFailure()
                    join(it, MultiplayerPage.HUB)
                },
                onOpenWifi = actions.openWifiSettings,
                onBack = {
                    viewModel.dismissFailure()
                    page = MultiplayerPage.HUB
                },
            )
            MultiplayerPage.PROFILE -> MultiplayerProfileScreen(
                viewModel = viewModel,
                pad = pad,
                onBack = { page = previous.takeIf { it != MultiplayerPage.PROFILE } ?: MultiplayerPage.HUB },
            )
        }
    }
    }
}

@Composable
fun MultiplayerPermission(onContinue: () -> Unit, onSkip: () -> Unit, onBack: () -> Unit) {
    val colors = watermelon
    val focus = remember { FocusRequester() }
    BackHandler { onSkip() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxSize()) {
        MultiplayerHeader(stringResource(R.string.mp_perm_title), onBack = onBack) {
            Mono(stringResource(R.string.mp_first_time))
        }
        Row(Modifier.weight(1f).fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.width(236.dp).fillMaxHeight().panel(colors, 12.dp), contentAlignment = Alignment.Center) {
                Waves(Modifier.size(220.dp))
                Mono(stringResource(R.string.mp_perm_radar), Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), size = 10.sp)
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val ask = stringResource(if (Build.VERSION.SDK_INT >= 33) R.string.mp_perm_nearby else R.string.mp_perm_location)
                Text(
                    buildAnnotatedString {
                        val text = stringResource(R.string.mp_perm_body, ask)
                        val start = text.indexOf(ask)
                        append(text)
                        if (start >= 0) addStyle(SpanStyle(color = colors.goodText), start, start + ask.length)
                    },
                    color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
                PermissionPoint(true, stringResource(R.string.mp_perm_find), stringResource(R.string.mp_perm_find_sub))
                PermissionPoint(true, stringResource(R.string.mp_perm_direct), stringResource(R.string.mp_perm_direct_sub))
                PermissionPoint(false, stringResource(R.string.mp_perm_private), stringResource(R.string.mp_perm_private_sub))
                Box(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MenuTile(onContinue, Modifier.weight(1.5f).height(50.dp).focusRequester(focus)) { TileTitle(stringResource(R.string.mp_continue), size = 15.sp) }
                    MenuTile(onSkip, Modifier.weight(1f).height(50.dp)) { TileTitle(stringResource(R.string.mp_not_now), size = 15.sp) }
                }
            }
        }
        MultiplayerFooter {
            Hint("A", stringResource(R.string.mp_hint_choose))
            Hint("B", stringResource(R.string.multiplayer_back))
            Grow()
            Mono(stringResource(R.string.mp_perm_without).uppercase(), size = 10.sp, spacing = 0.5.sp)
        }
    }
}

@Composable
private fun PermissionPoint(yes: Boolean, title: String, detail: String) {
    val colors = watermelon
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(tileColor(colors, false, false)).padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Mono(if (yes) "✓" else "✕", Modifier.width(18.dp).padding(top = 2.dp), color = if (yes) colors.goodText else colors.text2, size = 11.sp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TileTitle(title, size = 14.sp)
            Mono(detail.uppercase(), size = 10.sp, spacing = 0.5.sp)
        }
    }
}

@Composable
private fun Waves(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "waves")
    val first by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Restart), label = "first")
    val samples = listOf(
        MultiplayerProfile("Mara", "", 8, "diamond", 1, 1),
        MultiplayerProfile("Leo", "", 11, "bolt", 1, 1),
        MultiplayerProfile("Sofi", "", 5, "flower", 1, 1),
        MultiplayerProfile("", "", 2, "star", 1, 1),
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        listOf(first, (first + 0.5f) % 1f).forEach { phase ->
            Box(Modifier.size(220.dp).scale(0.35f + phase * 0.65f).alpha(1f - phase).clip(CircleShape)
                .border(2.dp, watermelon.green.copy(alpha = 0.55f), CircleShape))
        }
        Box(Modifier.size(150.dp).border(1.dp, watermelon.text.copy(alpha = 0.12f), CircleShape))
        MultiplayerAvatar(samples[3], 64.dp)
        MultiplayerAvatar(samples[0], 36.dp, Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 30.dp))
        MultiplayerAvatar(samples[1], 32.dp, Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, bottom = 40.dp))
        MultiplayerAvatar(samples[2], 30.dp, Modifier.align(Alignment.BottomStart).padding(start = 40.dp, bottom = 44.dp))
    }
}

@Composable
fun multiplayerTitle(): AnnotatedString {
    val title = stringResource(R.string.multiplayer_title)
    val green = watermelon.green
    return buildAnnotatedString {
        if (title.startsWith("Multi") && title.length > 5) {
            append("Multi")
            withStyle(SpanStyle(color = green)) { append(title.substring(5)) }
        } else append(title)
    }
}

@Composable
fun MultiplayerHub(
    viewModel: MultiplayerViewModel,
    pad: SharedFlow<Int>,
    initialRomUri: String? = null,
    gbaSelected: GbaGameRef? = null,
    gbaGames: List<GbaGameRef> = emptyList(),
    dsGames: List<Rom> = emptyList(),
    gbaRooms: List<GbaRoom> = emptyList(),
    onGbaSelected: (GbaGameRef?) -> Unit = {},
    onCreateGba: () -> Unit = {},
    onCreateGbaLobby: () -> Unit = {},
    onGbaHost: (String) -> Unit = {},
    onGbaJoin: (String) -> Unit = {},
    onCreate: () -> Unit,
    onCode: () -> Unit,
    onProfile: () -> Unit,
    onJoin: (MultiplayerViewModel.Nearby) -> Unit,
    onOnlineDone: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = watermelon
    val profile by viewModel.profile.collectAsState()
    val rawNearby by viewModel.nearby.collectAsState()
    val failure by viewModel.failure.collectAsState()
    val context = LocalContext.current
    val library by viewModel.roms.collectAsState()
    val focus = remember { FocusRequester() }
    var hubSelectedRom by remember { mutableStateOf<Rom?>(null) }
    var showPickerSheet by remember { mutableStateOf(false) }
    var showOnlineSheet by remember { mutableStateOf(false) }
    var showGbaSheet by remember { mutableStateOf(false) }
    var coverEditRom by remember { mutableStateOf<Rom?>(null) }
    var coverEditGba by remember { mutableStateOf<GbaGameRef?>(null) }
    var pickerCoverRevision by remember { mutableStateOf(0) }
    val effectiveCoverRevision = pickerCoverRevision

    val nearby = remember(rawNearby, hubSelectedRom, library) {
        if (hubSelectedRom == null) rawNearby else {
            rawNearby.filter { room ->
                val rom = matchRom(library.asSequence(), room.game)
                rom == null || rom.uri != hubSelectedRom?.uri
            }
        }
    }

    LaunchedEffect(library, initialRomUri) {
        if (initialRomUri != null && hubSelectedRom == null) {
            hubSelectedRom = library.firstOrNull { it.uri.toString() == initialRomUri }
                ?: library.firstOrNull { it.name == initialRomUri.substringAfterLast('/') }
        }
    }

    BackHandler { onBack() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(pad) {
        pad.collect {
            when (it) {
                KeyEvent.KEYCODE_BUTTON_X -> { showOnlineSheet = false; showGbaSheet = false; if (gbaSelected != null && hubSelectedRom == null) onCreateGbaLobby() else onCreate() }
                KeyEvent.KEYCODE_BUTTON_Y -> { showOnlineSheet = false; showGbaSheet = false; onCode() }
                KeyEvent.KEYCODE_BUTTON_SELECT -> onProfile()
            }
        }
    }

    val createAction = { showOnlineSheet = false; showGbaSheet = false; if (gbaSelected != null && hubSelectedRom == null) onCreateGbaLobby() else onCreate() }
    val codeAction = { showOnlineSheet = false; showGbaSheet = false; onCode() }
    val cloudAction = { if (gbaSelected != null && hubSelectedRom == null) { showOnlineSheet = false; showGbaSheet = true } else { showGbaSheet = false; showOnlineSheet = true } }

    Column(Modifier.fillMaxSize()) {
        MultiplayerHeader(multiplayerTitle(), onBack = null, leading = { WatermelonMark(width = 34.dp) }) {
            Pressable(onClick = onProfile, shape = RoundedCornerShape(21.dp), background = colors.surface2, border = null,
                label = stringResource(R.string.mp_profile_cd, profile.nickname)) {
                Row(Modifier.height(42.dp).padding(start = 5.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MultiplayerAvatar(profile, 32.dp)
                    Text(profile.nickname, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuTile(createAction, Modifier.weight(1f).height(52.dp).focusRequester(focus).onFocusChanged { if (it.isFocused) viewModel.focus.value = null }) {
                Icon(Icons.Filled.Add, null, tint = colors.text, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                TileTitle(stringResource(R.string.mp_create_title), Modifier.weight(1f))
            }
            MenuTile(codeAction, Modifier.weight(1f).height(52.dp).onFocusChanged { if (it.isFocused) viewModel.focus.value = null }) {
                Icon(Icons.Filled.Keyboard, null, tint = colors.text, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                TileTitle(stringResource(R.string.mp_enter_code), Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuTile(cloudAction, Modifier.weight(1f).height(52.dp)) {
                Icon(Icons.Filled.Cloud, null, tint = colors.gold, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                TileTitle(stringResource(R.string.mp_online_room), Modifier.weight(1f))
            }
            val selectedTitle = hubSelectedRom?.let { it.config.customName ?: it.name } ?: gbaSelected?.title ?: stringResource(R.string.mp_select_game_to_play)
            MenuTile({ showPickerSheet = true }, Modifier.weight(1f).height(52.dp)) {
                Icon(Icons.Filled.SportsEsports, null, tint = colors.green, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Mono(stringResource(R.string.mp_selected_game_label).uppercase(), color = colors.text2, size = 10.sp)
                    Text(selectedTitle, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        val displayRoomsCount = if (gbaSelected != null) gbaRooms.size else nearby.size
        Column(Modifier.weight(1f).padding(start = 16.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.mp_nearby), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
                Pulse()
                Mono(stringResource(R.string.mp_searching).uppercase())
                Grow()
                Mono(pluralStringResource(R.plurals.mp_rooms, displayRoomsCount, displayRoomsCount), color = colors.text2, size = 11.sp, spacing = 0.sp)
            }
            failure?.let { value ->
                if (value is MultiplayerViewModel.Failure.Message) Text(stringResource(value.text), color = colors.goldText, fontSize = 14.sp,
                    lineHeight = 19.sp, modifier = Modifier.padding(end = 16.dp))
            }
            if (displayRoomsCount == 0) {
                Text(stringResource(R.string.mp_nearby_empty), color = colors.text2, fontSize = 15.sp, lineHeight = 21.sp,
                    modifier = Modifier.widthIn(max = 520.dp).padding(end = 16.dp))
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 16.dp)) {
                if (gbaSelected != null) {
                    items(gbaRooms, key = { "gba-" + it.code }) { room ->
                        GbaRoomCard(room) { onGbaJoin(room.code) }
                    }
                } else {
                    items(nearby, key = { it.key }) { room ->
                        RoomCard(room, matchRom(library.asSequence(), room.game), onJoin) { viewModel.focus.value = MultiplayerFocus.Room(room) }
                    }
                }
            }
        }
    }

    if (showOnlineSheet) {
        OnlineRoomSheet(
            context = context,
            onHostOnline = { relayHostPort, roomCode ->
                showOnlineSheet = false
                viewModel.hostOnline(relayHostPort, roomCode) { ok ->
                    if (ok) onOnlineDone()
                }
            },
            onJoinOnline = { relayHostPort, roomCode ->
                showOnlineSheet = false
                viewModel.joinOnline(relayHostPort, roomCode) { ok ->
                    if (ok) onOnlineDone()
                }
            },
            onDismiss = { showOnlineSheet = false }
        )
    }

    if (showGbaSheet) {
        GbaOnlineSheet(
            context = context,
            onHost = { showGbaSheet = false; onCreateGba() },
            onJoin = { showGbaSheet = false; onGbaJoin(it) },
            onDismiss = { showGbaSheet = false },
        )
    }

    if (showPickerSheet) {
        GamePickerOverlay(
            roms = (library + dsGames).distinctBy { it.uri.toString() },
            onSelect = { selected ->
                onGbaSelected(null)
                hubSelectedRom = selected
                showPickerSheet = false
            },
            onDismiss = { showPickerSheet = false },
            gbaGames = gbaGames,
            onSelectGba = { g ->
                hubSelectedRom = null
                onGbaSelected(g)
                showPickerSheet = false
            },
            onSelectNone = {
                hubSelectedRom = null
                onGbaSelected(null)
                showPickerSheet = false
            },
            onEditCoverRom = { coverEditRom = it },
            onEditCoverGba = { coverEditGba = it },
            coverRevision = effectiveCoverRevision,
            showEditIcon = false,
        )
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
}

@Composable
fun Pulse() {
    val transition = rememberInfiniteTransition(label = "pulse")
    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Restart), label = "phase")
    Box(Modifier.size(8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(8.dp).scale(1f + phase * 1.6f).alpha(0.75f * (1f - phase)).clip(CircleShape).background(watermelon.green))
        Box(Modifier.size(8.dp).clip(CircleShape).background(watermelon.green))
    }
}

@Composable
fun roomTitle(room: MultiplayerViewModel.Nearby): String =
    if (room.play == MultiplayerRoom.Play.CHAT) stringResource(R.string.mp_play_chat) else room.game

@Composable
fun roomMeta(room: MultiplayerViewModel.Nearby): Pair<String, Color> {
    val colors = watermelon
    val other = room.app.isNotEmpty() && room.app != MultiplayerNearby.OWN_APP
    val kind = when {
        other -> room.app.uppercase()
        room.play == MultiplayerRoom.Play.DOWNLOAD -> stringResource(R.string.mp_tag_download)
        room.direct -> stringResource(R.string.mp_tag_direct)
        else -> stringResource(R.string.mp_tag_wifi)
    }
    val color = when {
        other -> colors.appText
        room.direct -> colors.goodText
        else -> colors.text2
    }
    return "${room.players}/${room.maximum} · $kind" to color
}

@Composable
private fun OnlineRoomSheet(
    context: Context,
    onHostOnline: (relayHostPort: String, roomCode: String) -> Unit,
    onJoinOnline: (relayHostPort: String, roomCode: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val prefs = remember { context.getSharedPreferences("pocketlink_online_relay", Context.MODE_PRIVATE) }
    val defaultRelay = ""
    var relayServer by remember { mutableStateOf(prefs.getString("relay_server", defaultRelay) ?: defaultRelay) }
    var joinCode by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }

    fun randomRoomCode(): String {
        return (1..6).map { MultiplayerRoom.CODE_ALPHABET.random() }.joinToString("")
    }

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 560.dp).heightIn(max = 560.dp), bottomSheet = true, imePadding = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(32.dp)) {
            Text(stringResource(R.string.mp_online_room_title), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            AppBadge(stringResource(R.string.mp_tag_relay))
        }
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp, max = 220.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = relayServer,
                onValueChange = {
                    relayServer = it
                    prefs.edit().putString("relay_server", it).apply()
                },
                label = { Text(stringResource(R.string.mp_relay_server_label)) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                colors = TextFieldDefaults.outlinedTextFieldColors(
                    textColor = colors.text,
                    cursorColor = colors.red,
                ),
            )
            OutlinedTextField(
                value = joinCode,
                onValueChange = { if (it.length <= 6) joinCode = it.uppercase() },
                label = { Text(stringResource(R.string.mp_enter_room_code_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = TextFieldDefaults.outlinedTextFieldColors(
                    textColor = colors.text,
                    cursorColor = colors.red,
                ),
            )
        }
        Spacer(Modifier.height(4.dp))
        Pressable(
            onClick = {
                val generatedCode = randomRoomCode()
                onHostOnline(relayServer, generatedCode)
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(24.dp),
            background = colors.surface2,
            border = colors.text.copy(alpha = 0.13f),
        ) {
            Text(
                stringResource(R.string.mp_host_online_room),
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Spacer(Modifier.height(4.dp))
        Pressable(
            onClick = {
                if (joinCode.length == 6) {
                    onJoinOnline(relayServer, joinCode)
                }
            },
            enabled = joinCode.length == 6,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(24.dp),
            background = if (joinCode.length == 6) colors.green else colors.surface2,
            border = null,
        ) {
            Text(
                stringResource(R.string.mp_join_online_room),
                color = Color.White,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun RoomCard(room: MultiplayerViewModel.Nearby, rom: Rom?, onJoin: (MultiplayerViewModel.Nearby) -> Unit, onFocused: () -> Unit) {
    val colors = watermelon
    val (meta, tint) = roomMeta(room)
    val name = stringResource(R.string.mp_room_of, room.host.nickname)
    Column(Modifier.width(136.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pressable(onClick = { onJoin(room) }, modifier = Modifier.size(136.dp, 122.dp).onFocusChanged { if (it.isFocused) onFocused() }, border = colors.text.copy(alpha = 0.13f), label = name) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(painter = painterResource(R.drawable.ic_pokeball), contentDescription = null, tint = colors.text2, modifier = Modifier.size(64.dp))
            }
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(38.dp).clip(CircleShape).background(colors.bg), contentAlignment = Alignment.Center) {
                MultiplayerAvatar(room.host, 34.dp)
            }
        }
        Text(name, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Mono(meta, color = tint, spacing = 0.5.sp)
    }
}

@Composable
fun MultiplayerSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, bottomSheet: Boolean = false, imePadding: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val colors = watermelon
    BackHandler { onDismiss() }
    Box(
        Modifier.fillMaxSize().background(Color(0xB80A090C)).let { if (imePadding) it.imePadding() else it },
        contentAlignment = if (bottomSheet) Alignment.BottomCenter else Alignment.Center,
    ) {
        Column(
            Modifier.then(modifier)
                .padding(if (bottomSheet) 0.dp else 16.dp).shadow(18.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(colors.surface)
                .border(1.dp, colors.text.copy(alpha = 0.13f), RoundedCornerShape(14.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
fun ConfirmOverlay(title: String, body: String, actions: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    val colors = watermelon
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 460.dp)) {
        Text(title, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 21.sp, letterSpacing = (-0.3).sp)
        Text(body, color = colors.text2, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(bottom = 4.dp))
        actions.forEachIndexed { index, (label, action) ->
            MenuTile(action, Modifier.fillMaxWidth().height(48.dp).let { if (index == 0) it.focusRequester(focus) else it }) {
                TileTitle(label, Modifier.weight(1f))
            }
        }
    }
}

private fun relayHostPort(context: Context): Pair<String, Int> {
    val raw = context.getSharedPreferences("pocketlink_online_relay", Context.MODE_PRIVATE)
        .getString("relay_server", "").orEmpty().trim()
    if (raw.isEmpty()) return "172.198.49.173" to 42070
    val host = raw.substringBefore(":").trim().ifEmpty { "172.198.49.173" }
    val port = raw.substringAfter(":", "").toIntOrNull()?.coerceIn(1, 65535) ?: 42070
    return host to port
}

private fun writeGbaLink(context: Context, host: String, port: Int, code: String) {
    context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
        .putString("link_mode", "ONLINE").putString("link_host", host)
        .putInt("link_port", port)
        .putString("link_room_code", code.uppercase().filter { it.isLetterOrDigit() }.take(6))
        .apply()
}

private fun launchGba(context: Context, g: GbaGameRef) {
    val intent = Intent().setClassName(context.packageName,
            "com.khais42x.pocketlink.omni.gba.GbaLaunchActivity")
        .setData(Uri.parse(g.uri))
        .putExtra("com.khais42x.pocketlink.omni.gba.DISPLAY_NAME", g.fileName)
        .putExtra("com.khais42x.pocketlink.omni.gba.INNER_EXTENSION", g.innerExtension)
        .putExtra("com.khais42x.pocketlink.omni.gba.PATCH", g.patchUri)
    context.startActivity(intent)
}

private fun randomGbaCode(): String {
    return (1..6).map { MultiplayerRoom.CODE_ALPHABET.random() }.joinToString("")
}

@Composable
private fun GbaOnlineSheet(
    context: Context,
    onHost: () -> Unit,
    onJoin: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val prefs = remember { context.getSharedPreferences("pocketlink_online_relay", Context.MODE_PRIVATE) }
    val defaultRelay = ""
    var relayServer by remember { mutableStateOf(prefs.getString("relay_server", defaultRelay) ?: defaultRelay) }
    var joinCode by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 560.dp).heightIn(max = 560.dp), bottomSheet = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(32.dp)) {
            Text(stringResource(R.string.mp_online_room_title), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            AppBadge(stringResource(R.string.mp_tag_relay))
        }
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp, max = 220.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = relayServer,
                onValueChange = {
                    relayServer = it
                    prefs.edit().putString("relay_server", it).apply()
                },
                label = { Text(stringResource(R.string.mp_relay_server_label)) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                colors = TextFieldDefaults.outlinedTextFieldColors(
                    textColor = colors.text,
                    cursorColor = colors.red,
                ),
            )
            OutlinedTextField(
                value = joinCode,
                onValueChange = { if (it.length <= 6) joinCode = it.uppercase() },
                label = { Text(stringResource(R.string.mp_enter_room_code_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = TextFieldDefaults.outlinedTextFieldColors(
                    textColor = colors.text,
                    cursorColor = colors.red,
                ),
            )
        }
        Spacer(Modifier.height(4.dp))
        Pressable(
            onClick = onHost,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(24.dp),
            background = colors.surface2,
            border = colors.text.copy(alpha = 0.13f),
        ) {
            Text(
                stringResource(R.string.mp_host_online_room),
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Spacer(Modifier.height(4.dp))
        Pressable(
            onClick = { if (joinCode.length == 6) onJoin(joinCode) },
            enabled = joinCode.length == 6,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(24.dp),
            background = if (joinCode.length == 6) colors.green else colors.surface2,
            border = null,
        ) {
            Text(
                stringResource(R.string.mp_join_online_room),
                color = Color.White,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun GbaRoomCard(room: GbaRoom, onJoin: () -> Unit) {
    val colors = watermelon
    Column(Modifier.width(136.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pressable(onClick = onJoin, modifier = Modifier.size(136.dp, 122.dp), border = colors.text.copy(alpha = 0.13f), label = room.code) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(painter = painterResource(R.drawable.ic_pokeball), contentDescription = null, tint = colors.text2, modifier = Modifier.size(64.dp))
            }
        }
        Text(room.code, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Mono("${room.players}/2 · GBA", color = colors.text2, spacing = 0.5.sp)
    }
}
