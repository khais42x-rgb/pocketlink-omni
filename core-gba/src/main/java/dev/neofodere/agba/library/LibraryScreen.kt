package dev.neofodere.agba.library

import android.graphics.Bitmap
import android.widget.Toast
import dev.neofodere.agba.app
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.window.Dialog
import dev.neofodere.agba.settings.currentSettingsColors
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.neofodere.agba.R
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.PlayStats
import dev.neofodere.agba.data.ViewMode
import dev.neofodere.agba.ui.AccentGreen
import dev.neofodere.agba.ui.AgbaHeader
import dev.neofodere.agba.ui.ConsoleCover
import dev.neofodere.agba.ui.containerColor
import dev.neofodere.agba.ui.iconBadgeContainerColor
import dev.neofodere.agba.ui.iconBadgeContentColor
import dev.neofodere.agba.ui.pillContainerColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onPlay: (Game) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRomFolders: () -> Unit,
    onPickCover: (Game) -> Unit,
    onShortcut: (Game) -> Unit,
    onCheats: (Game) -> Unit,
    onImportSave: (Game) -> Unit,
    onExportSave: (Game) -> Unit,
    onBackToOmni: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.toastMessages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    var searching by remember { mutableStateOf(false) }
    var showMultiplayer by remember { mutableStateOf(false) }
    var actionGame by remember { mutableStateOf<Game?>(null) }
    var renameGame by remember { mutableStateOf<Game?>(null) }

    val matchingGames = remember(viewModel.games, viewModel.platform, viewModel.query) {
        viewModel.games.filter {
            (viewModel.platform == null || it.platform == viewModel.platform) &&
                (viewModel.query.isBlank() || it.title.contains(viewModel.query, ignoreCase = true))
        }
    }
    val visible = remember(matchingGames, viewModel.recentSort, viewModel.recentIds) {
        if (viewModel.recentSort) {
            matchingGames.sortedBy { game -> viewModel.recentIds.indexOf(game.id).let { if (it < 0) Int.MAX_VALUE else it } }
        } else {
            matchingGames.sortedBy { it.title.lowercase() }
        }
    }
    val recentGames = remember(viewModel.games, viewModel.recentIds, viewModel.platform, viewModel.query) {
        val byId = viewModel.games.associateBy { it.id }
        viewModel.recentIds.mapNotNull(byId::get).filter {
            (viewModel.platform == null || it.platform == viewModel.platform) &&
                (viewModel.query.isBlank() || it.title.contains(viewModel.query, ignoreCase = true))
        }.take(12)
    }
    val play: (Game) -> Unit = { game -> viewModel.markPlayed(game); onPlay(game) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AgbaHeader(
                title = stringResource(R.string.app_name),
                onBack = onBackToOmni,
                titleContent = if (searching) {
                    {
                        TextField(
                            value = viewModel.query,
                            onValueChange = { viewModel.query = it },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.search_games)) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                        )
                    }
                } else {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = null,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Text(
                                text = buildAnnotatedString {
                                    append("PocketLink ")
                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                                        append("GBA")
                                    }
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                },
                actions = {
                    val linkActive = viewModel.settings.linkMode != "OFF"
                    Surface(
                        onClick = { showMultiplayer = true },
                        shape = RoundedCornerShape(50),
                        color = if (linkActive) iconBadgeContainerColor() else pillContainerColor(),
                        modifier = Modifier
                            .height(34.dp)
                            .border(
                                1.dp,
                                if (linkActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(50),
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_link),
                                contentDescription = null,
                                tint = if (linkActive) iconBadgeContentColor() else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.multiplayer),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    IconButton(onClick = {
                        searching = !searching
                        if (!searching) viewModel.query = ""
                    }) {
                        Icon(
                            painter = painterResource(if (searching) R.drawable.ic_close else R.drawable.ic_search),
                            contentDescription = stringResource(R.string.search),
                        )
                    }
                    IconButton(onClick = { viewModel.toggleViewMode() }) {
                        Icon(
                            painter = painterResource(
                                if (viewModel.viewMode == ViewMode.COVERS) R.drawable.ic_view_list else R.drawable.ic_view_grid,
                            ),
                            contentDescription = stringResource(R.string.switch_view),
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = stringResource(R.string.settings),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PlatformTabs(viewModel.platform) { viewModel.platform = it }
            if (viewModel.scanning || viewModel.fetchingCovers) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (recentGames.isNotEmpty() && !searching) {
                Text(
                    text = stringResource(R.string.continue_playing),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(recentGames, key = { "recent-${it.id}" }) { game ->
                        val stats = viewModel.playStats[game.id]
                        ContinuePlayingCard(
                            game = game,
                            stats = stats,
                            viewModel = viewModel,
                            onClick = { play(game) },
                            onLongPress = { actionGame = game },
                        )
                    }
                }
            }
            if (viewModel.hasDirectories && visible.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.all_games),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    SortPill(
                        label = if (!viewModel.recentSort) "${stringResource(R.string.sort_az)} ↑" else stringResource(R.string.sort_az),
                        selected = !viewModel.recentSort,
                        onClick = { if (viewModel.recentSort) viewModel.toggleSort() },
                    )
                    SortPill(
                        label = stringResource(R.string.sort_recent),
                        selected = viewModel.recentSort,
                        onClick = { if (!viewModel.recentSort) viewModel.toggleSort() },
                    )
                    SortPill(
                        label = stringResource(if (viewModel.fetchingCovers) R.string.fetching_covers else R.string.fetch_covers),
                        selected = false,
                        enabled = !viewModel.fetchingCovers,
                        onClick = { viewModel.fetchMissingCovers(auto = false) },
                    )
                }
                Text(
                    text = stringResource(R.string.games_count, visible.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
                )
            }
            when {
                !viewModel.hasDirectories -> EmptyState(
                    message = stringResource(R.string.library_setup_message),
                    actionLabel = stringResource(R.string.open_settings),
                    onAction = onOpenRomFolders,
                )
                visible.isEmpty() && !viewModel.scanning -> EmptyState(
                    message = stringResource(R.string.no_games),
                    actionLabel = stringResource(R.string.rescan),
                    onAction = { viewModel.refresh() },
                )
                viewModel.viewMode == ViewMode.COVERS -> CoverGrid(
                    games = visible,
                    playStats = viewModel.playStats,
                    viewModel = viewModel,
                    onPlay = play,
                    onLongPress = { actionGame = it },
                    modifier = Modifier.weight(1f).navigationBarsPadding(),
                )
                else -> GameList(
                    games = visible,
                    playStats = viewModel.playStats,
                    viewModel = viewModel,
                    onPlay = play,
                    onOptions = { actionGame = it },
                    modifier = Modifier.weight(1f).navigationBarsPadding(),
                )
            }
        }
    }

    actionGame?.let { game ->
        GameActionsDialog(
            game = game,
            hasCover = viewModel.hasCover(game),
            onDismiss = { actionGame = null },
            onPlay = { actionGame = null; viewModel.markPlayed(game); onPlay(game) },
            onPickCover = { actionGame = null; onPickCover(game) },
            onRename = { actionGame = null; renameGame = game },
            onRemoveCover = { actionGame = null; viewModel.removeCover(game) },
            onShortcut = { actionGame = null; onShortcut(game) },
            onCheats = { actionGame = null; onCheats(game) },
            onImportSave = { actionGame = null; onImportSave(game) },
            onExportSave = { actionGame = null; onExportSave(game) },
        )
    }

    renameGame?.let { game ->
        RenameDialog(
            game = game,
            hasCustomTitle = viewModel.hasCustomTitle(game),
            onDismiss = { renameGame = null },
            onConfirm = { viewModel.rename(game, it); renameGame = null },
        )
    }

    if (showMultiplayer) {
        MultiplayerDialog(viewModel, onDismiss = { showMultiplayer = false })
    }
}

@Composable
private fun ContinuePlayingCard(
    game: Game,
    stats: PlayStats?,
    viewModel: LibraryViewModel,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(124.dp)
            .pointerInput(game.id) {
                detectTapGestures(onTap = { onClick() }, onLongPress = { onLongPress() })
            },
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(124.dp)
                .clip(RoundedCornerShape(15.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(15.dp)),
        ) {
            GameArt(game, viewModel, Modifier.fillMaxSize())
            PlatformPill(
                label = game.platform.shortLabel,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = game.title,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_play),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        Text(
            text = formatLastPlayed(stats?.lastPlayedMs ?: 0L),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlatformPill(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SortPill(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = if (selected) AccentGreen else pillContainerColor(),
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF052E16) else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
fun MultiplayerDialog(viewModel: LibraryViewModel, onDismiss: () -> Unit) {
    var mode by remember { mutableStateOf(viewModel.settings.linkMode) }
    var host by remember { mutableStateOf(viewModel.settings.linkHost) }
    var port by remember { mutableStateOf(viewModel.settings.linkPort.toString()) }
    var roomCode by remember { mutableStateOf(viewModel.settings.linkRoomCode) }
    var localGameId by remember { mutableStateOf(viewModel.settings.linkLocalGameId) }
    var pickingP2 by remember { mutableStateOf(false) }

    val gbaGames = remember(viewModel.games) { viewModel.games.filter { it.platform == Platform.GBA } }
    val selectedP2 = remember(localGameId, gbaGames) { gbaGames.firstOrNull { it.id == localGameId } }
    val validPort = port.toIntOrNull()?.let { it in 1..65535 } == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.multiplayer), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { mode = "OFF" },
                ) {
                    RadioButton(selected = mode == "OFF", onClick = { mode = "OFF" })
                    Text(stringResource(R.string.off))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { mode = "LOCAL" },
                ) {
                    RadioButton(selected = mode == "LOCAL", onClick = { mode = "LOCAL" })
                    Column {
                        Text(stringResource(R.string.link_local), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.local_link_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { mode = "REMOTE" },
                ) {
                    RadioButton(selected = mode == "REMOTE", onClick = { mode = "REMOTE" })
                    Text(stringResource(R.string.link_remote))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { mode = "ONLINE" },
                ) {
                    RadioButton(selected = mode == "ONLINE", onClick = { mode = "ONLINE" })
                    Text(stringResource(R.string.online_room))
                }

                if (mode == "LOCAL") {
                    Surface(
                        onClick = { pickingP2 = true },
                        shape = RoundedCornerShape(12.dp),
                        color = containerColor(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                stringResource(R.string.player_2_rom),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                selectedP2?.title ?: stringResource(R.string.same_as_player_1),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (mode == "REMOTE" || mode == "ONLINE") {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text(stringResource(R.string.server_address)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter(Char::isDigit).take(5) },
                        label = { Text("UDP port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = roomCode,
                        onValueChange = { roomCode = it.uppercase().filter(Char::isLetterOrDigit).take(6) },
                        label = { Text(stringResource(R.string.room_code)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val safePort = port.toIntOrNull()?.coerceIn(1, 65535) ?: 42070
                    viewModel.saveLinkSettings(mode, host, safePort, roomCode, localGameId)
                    onDismiss()
                },
                enabled = (mode !in setOf("REMOTE", "ONLINE")) || (validPort && roomCode.length == 6),
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )

    if (pickingP2) {
        AlertDialog(
            onDismissRequest = { pickingP2 = false },
            title = { Text(stringResource(R.string.player_2_rom)) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                localGameId = null
                                pickingP2 = false
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = localGameId == null, onClick = null)
                        Text(stringResource(R.string.same_as_player_1), modifier = Modifier.padding(start = 10.dp))
                    }
                    gbaGames.forEach { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    localGameId = candidate.id
                                    pickingP2 = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = localGameId == candidate.id, onClick = null)
                            Text(
                                candidate.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingP2 = false }) { Text(stringResource(R.string.close)) }
            },
        )
    }
}

@Composable
private fun PlatformTabs(selected: Platform?, onSelect: (Platform?) -> Unit) {
    val tabs = listOf<Pair<String, Platform?>>(stringResource(R.string.all_platforms) to null) + Platform.entries.map { it.label to it }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEach { (label, platform) ->
            val active = selected == platform
            Surface(
                onClick = { onSelect(platform) },
                shape = RoundedCornerShape(50),
                color = if (active) AccentGreen else pillContainerColor(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (platform != null) {
                        Image(
                            painter = painterResource(platform.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) Color(0xFF052E16) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(message: String, actionLabel: String, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.size(16.dp))
        Button(
            onClick = onAction,
            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color(0xFF052E16)),
        ) { Text(actionLabel) }
    }
}

@Composable
private fun CoverGrid(
    games: List<Game>,
    playStats: Map<String, PlayStats>,
    viewModel: LibraryViewModel,
    onPlay: (Game) -> Unit,
    onLongPress: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(games, key = { it.id }) { game ->
            val stats = playStats[game.id]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(15.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(15.dp))
                    .pointerInput(game.id) {
                        detectTapGestures(onTap = { onPlay(game) }, onLongPress = { onLongPress(game) })
                    },
            ) {
                GameArt(game, viewModel, Modifier.fillMaxSize())
                PlatformPill(
                    label = game.platform.shortLabel,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = game.title,
                        color = Color.White,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatPlayDuration(stats?.playTimeMs ?: 0L, stringResource(R.string.not_played)),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun GameList(
    games: List<Game>,
    playStats: Map<String, PlayStats>,
    viewModel: LibraryViewModel,
    onPlay: (Game) -> Unit,
    onOptions: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(games, key = { it.id }) { game ->
            val stats = playStats[game.id]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(containerColor())
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .pointerInput(game.id) {
                        detectTapGestures(onTap = { onPlay(game) }, onLongPress = { onOptions(game) })
                    }
                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp))) {
                    GameArt(game, viewModel, Modifier.fillMaxSize())
                    PlatformPill(
                        label = game.platform.shortLabel,
                        modifier = Modifier.align(Alignment.TopStart).padding(3.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        game.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = formatPlayDuration(stats?.playTimeMs ?: 0L, stringResource(R.string.not_played)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onOptions(game) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = stringResource(R.string.settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun GameArt(game: Game, viewModel: LibraryViewModel, modifier: Modifier) {
    val coverRevision = viewModel.coverRevision
    val bitmap by produceState<Bitmap?>(null, game.id, coverRevision) {
        value = withContext(Dispatchers.IO) { viewModel.loadCover(game, 400) }
    }
    val current = bitmap
    Box(modifier) {
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = game.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            ConsoleCover(game.platform)
        }
    }
}

@Composable
fun GameActionsDialog(
    game: Game,
    hasCover: Boolean,
    isFavorite: Boolean = false,
    displayTitle: String = game.title,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPickCover: () -> Unit,
    onRename: () -> Unit,
    onRemoveCover: () -> Unit,
    onShortcut: () -> Unit,
    onCheats: () -> Unit,
    onImportSave: () -> Unit,
    onExportSave: () -> Unit,
    onMultiplayer: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
) {
    val colors = currentSettingsColors()
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(17.dp),
            color = colors.card,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(9.dp)),
                    ) {
                        if (hasCover) {
                            val agbaApp = LocalContext.current.app
                            val coverBitmap by produceState<Bitmap?>(null, game.id) {
                                value = withContext(Dispatchers.IO) { agbaApp.library.loadCover(game.id, 200) }
                            }
                            val bmp = coverBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = displayTitle,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                ConsoleCover(game.platform)
                            }
                        } else {
                            ConsoleCover(game.platform)
                        }
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            color = colors.text,
                            fontSize = 15.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = game.platform.label,
                            color = colors.subtext,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
                Spacer(Modifier.height(6.dp))

                ActionRow(stringResource(R.string.play), R.drawable.ic_play, onPlay, colors.accent)
                if (onToggleFavorite != null) {
                    ActionRow(
                        if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                        if (isFavorite) R.drawable.ic_star_filled else R.drawable.ic_star,
                        onToggleFavorite,
                        if (isFavorite) Color(0xFFFFD23F) else colors.subtext,
                    )
                }
                ActionRow(stringResource(R.string.rename), R.drawable.ic_code, onRename, colors.subtext)
                ActionRow(stringResource(R.string.set_cover), R.drawable.ic_palette, onPickCover, colors.subtext)
                if (hasCover) ActionRow(stringResource(R.string.remove_cover), R.drawable.ic_close, onRemoveCover, colors.subtext)
                ActionRow(stringResource(R.string.add_to_home), R.drawable.ic_folder, onShortcut, colors.subtext)
                ActionRow(stringResource(R.string.cheats), R.drawable.ic_chip, onCheats, colors.subtext)
                ActionRow("Import save file", R.drawable.ic_load, onImportSave, colors.subtext)
                ActionRow("Send save file", R.drawable.ic_save, onExportSave, colors.subtext)
                if (onMultiplayer != null) ActionRow(stringResource(R.string.multiplayer), R.drawable.ic_link, onMultiplayer, colors.subtext)
            }
        }
    }
}

@Composable
fun ActionRow(label: String, iconRes: Int, onClick: () -> Unit, iconTint: Color = currentSettingsColors().subtext) {
    val colors = currentSettingsColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Icon(painter = painterResource(iconRes), contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            color = colors.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun RenameDialog(
    game: Game,
    hasCustomTitle: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(game.id) { mutableStateOf(game.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.display_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasCustomTitle) {
                    TextButton(onClick = { onConfirm("") }) { Text(stringResource(R.string.restore_name)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

fun formatPlayDuration(ms: Long, fallback: String = "0m"): String {
    if (ms < 60_000L) return if (ms == 0L) fallback else "<1m"
    val totalMinutes = ms / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
}

@Composable
private fun formatLastPlayed(timestampMs: Long): String {
    if (timestampMs <= 0L) return stringResource(R.string.not_played)
    val diff = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 2L -> stringResource(R.string.just_now)
        minutes < 60L -> stringResource(R.string.last_played_ago, "${minutes}m ago")
        hours < 24L -> stringResource(R.string.last_played_ago, "${hours}h ago")
        else -> stringResource(R.string.last_played_ago, "${days}d ago")
    }
}
