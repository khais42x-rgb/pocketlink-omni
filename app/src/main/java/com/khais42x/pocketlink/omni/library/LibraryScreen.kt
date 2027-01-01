package com.khais42x.pocketlink.omni.library

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import me.magnum.melonds.multiplayer.CoverEditorDialog
import me.magnum.melonds.multiplayer.CoverSpecArt
import me.magnum.melonds.multiplayer.CoverSpecStore
import me.magnum.melonds.multiplayer.templateFromBitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.khais42x.pocketlink.omni.R
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry
import com.khais42x.pocketlink.omni.ui.Manrope
import com.khais42x.pocketlink.omni.ui.SpaceGrotesk
import me.magnum.melonds.multiplayer.MultiplayerActivity
import com.khais42x.pocketlink.omni.ui.WatermelonCard
import com.khais42x.pocketlink.omni.ui.WatermelonColors
import com.khais42x.pocketlink.omni.ui.WatermelonRowSeparator
import com.khais42x.pocketlink.omni.ui.WatermelonSectionLabel
import com.khais42x.pocketlink.omni.ui.watermelon
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.GameIdResolver
import dev.neofodere.agba.data.PlayStats
import android.widget.Toast
import dev.neofodere.agba.data.ViewMode
import dev.neofodere.agba.library.LibraryViewModel
import dev.neofodere.agba.library.RenameDialog
import dev.neofodere.agba.ui.ConsoleCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val DsBoxArtAspectRatio: Float = 512f / 458f

enum class OmniFilter {
    ALL,
    FAVORITES,
    GBA,
    DS,
    GAMECUBE
}

enum class OmniSortMode {
    ALPHA,
    RECENT,
    MOST_PLAYED
}

fun cleanRomTitle(rawTitle: String): String {
    if (rawTitle.isBlank()) return rawTitle
    var name = rawTitle.replace("-", " ").replace("_", " ")
    name = name.replace(Regex("(?i)\\.(nkit|iso|gcz|rvz|wbfs|nds|agb|gba|gbc|gb|zip|7z)$"), "")
    name = name.replace(Regex("(?i)\\b(usa|europe|japan|en|friends|v1\\.\\d+|v2\\.\\d+)\\b"), "")
    name = name.replace(Regex("[\\[(].*?[\\])]"), "")
    name = name.trim().split("\\s+".toRegex()).joinToString(" ") { word ->
        word.lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
    return name.ifBlank { rawTitle }
}

@Composable
fun LibraryScreen(
    viewModel: ShellViewModel,
    coverRevision: Int,
    onAddFolder: () -> Unit,
    onLaunch: (RomEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMultiplayer: () -> Unit,
    onPickCover: (Game) -> Unit,
    onRemoveCover: (Game) -> Unit,
    onShortcut: (Game) -> Unit,
    onCheats: (Game) -> Unit,
    onImportSave: (Game) -> Unit,
    onExportSave: (Game) -> Unit,
    onRename: (Game, String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    isFavorite: (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mode = context.app.themeMode.value
    val isSystemDark = isSystemInDarkTheme()
    val darkTheme = when (mode) {
        dev.neofodere.agba.data.ThemeMode.AUTO -> isSystemDark
        dev.neofodere.agba.data.ThemeMode.LIGHT -> false
        dev.neofodere.agba.data.ThemeMode.DARK -> true
    }

    val colors = if (darkTheme) com.khais42x.pocketlink.omni.ui.DarkWatermelonColors else com.khais42x.pocketlink.omni.ui.LightWatermelonColors

    var showFolders by rememberSaveable { mutableStateOf(false) }
    var overflowOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(OmniFilter.ALL) }
    var sortMode by rememberSaveable { mutableStateOf(OmniSortMode.ALPHA) }
    var favoritesRevision by rememberSaveable { mutableIntStateOf(0) }

    var selectedActionEntry by remember { mutableStateOf<RomEntry?>(null) }
    var selectedActionGame by remember { mutableStateOf<Game?>(null) }
    var selectedNonGbaEntry by remember { mutableStateOf<RomEntry?>(null) }
    var renameGameTarget by remember { mutableStateOf<Game?>(null) }
    var showMultiplayerDialog by remember { mutableStateOf(false) }
    var coverSpecsRevision by remember { mutableStateOf(0) }
    var coverEditEntry by remember { mutableStateOf<RomEntry?>(null) }
    val effectiveCoverRevision = coverRevision + viewModel.coversRevision + coverSpecsRevision

    val agbaApp = remember { context.app }
    val uiPrefs = remember { context.getSharedPreferences("omni_ui", Context.MODE_PRIVATE) }
    var viewMode by remember {
        mutableStateOf(
            runCatching { ViewMode.valueOf(uiPrefs.getString("view_mode", "") ?: "") }.getOrDefault(ViewMode.COVERS)
        )
    }
    val agbaLibViewModel = remember { LibraryViewModel(context.applicationContext as android.app.Application) }

    // Load GBA library records and stats asynchronously off UI thread
    val gamesMap by produceState<Map<String, Game>>(
        initialValue = emptyMap(),
        key1 = viewModel.scanning,
        key2 = coverRevision,
    ) {
        value = withContext(Dispatchers.IO) {
            agbaApp.library.cachedGames().associateBy { it.id }
        }
    }

    val playStatsMap by produceState<Map<String, PlayStats>>(
        initialValue = emptyMap(),
        key1 = viewModel.scanning,
    ) {
        value = withContext(Dispatchers.IO) {
            agbaApp.library.playStats()
        }
    }

    val recentIds by produceState<List<String>>(
        initialValue = emptyList(),
        key1 = viewModel.scanning,
    ) {
        value = withContext(Dispatchers.IO) {
            agbaApp.library.recentIds()
        }
    }

    // Filter and Sort entries
    val filteredGames = remember(viewModel.visibleGames, selectedFilter, searchQuery, gamesMap, favoritesRevision) {
        viewModel.visibleGames.filter { entry ->
            val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
            val matchesFilter = when (selectedFilter) {
                OmniFilter.ALL -> true
                OmniFilter.FAVORITES -> isFavorite(resolved.gameId)
                OmniFilter.GBA -> entry.core == CoreId.GBA
                OmniFilter.DS -> entry.core == CoreId.DS
                OmniFilter.GAMECUBE -> entry.core == CoreId.GC
            }
            val matchesQuery = searchQuery.isBlank() ||
                    entry.title.contains(searchQuery, ignoreCase = true) ||
                    entry.name.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    val sortedGames = remember(filteredGames, sortMode, playStatsMap, recentIds, gamesMap) {
        when (sortMode) {
            OmniSortMode.ALPHA -> filteredGames.sortedBy { entry ->
                val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
                val title = gamesMap[resolved.gameId]?.title ?: entry.title
                cleanRomTitle(title).lowercase()
            }
            OmniSortMode.RECENT -> filteredGames.sortedByDescending { entry ->
                val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
                playStatsMap[resolved.gameId]?.lastPlayedMs ?: 0L
            }
            OmniSortMode.MOST_PLAYED -> filteredGames.sortedByDescending { entry ->
                val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
                playStatsMap[resolved.gameId]?.playTimeMs ?: 0L
            }
        }
    }

    val recentEntries = remember(viewModel.visibleGames, recentIds, playStatsMap, gamesMap) {
        viewModel.visibleGames.filter { entry ->
            val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
            val stats = playStatsMap[resolved.gameId]
            (stats?.lastPlayedMs ?: 0L) > 0L || recentIds.contains(resolved.gameId)
        }.sortedByDescending { entry ->
            val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
            playStatsMap[resolved.gameId]?.lastPlayedMs ?: 0L
        }.take(10)
    }

    Scaffold(
        modifier = modifier,
        containerColor = colors.bg,
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .background(colors.bg),
        ) {
            // Header Row (PocketLink DS Watermelon Style)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (searchOpen) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text("Search games...") },
                        trailingIcon = {
                            IconButton(onClick = {
                                searchOpen = false
                                searchQuery = ""
                            }) {
                                Icon(
                                    painter = painterResource(dev.neofodere.agba.R.drawable.ic_close),
                                    contentDescription = "Close",
                                    tint = colors.text,
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.omni_ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = buildAnnotatedString {
                                append("PocketLink ")
                                withStyle(SpanStyle(color = Color(0xFF38BDF8))) {
                                    append("Omni")
                                }
                            },
                            fontFamily = SpaceGrotesk,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    MultiplayerPillButton(onClick = onOpenMultiplayer)

                    Spacer(Modifier.width(4.dp))

                    IconButton(onClick = { searchOpen = !searchOpen }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            painter = painterResource(dev.neofodere.agba.R.drawable.ic_search),
                            contentDescription = "Search",
                            tint = colors.text2,
                        )
                    }
                    IconButton(onClick = {
                        viewMode = if (viewMode == ViewMode.COVERS) ViewMode.LIST else ViewMode.COVERS
                        uiPrefs.edit().putString("view_mode", viewMode.name).apply()
                    }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            painter = painterResource(
                                if (viewMode == ViewMode.COVERS) dev.neofodere.agba.R.drawable.ic_view_list
                                else dev.neofodere.agba.R.drawable.ic_view_grid
                            ),
                            contentDescription = "Switch View",
                            tint = colors.text2,
                        )
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(40.dp)) {
                        Icon(
                            painter = painterResource(dev.neofodere.agba.R.drawable.ic_settings),
                            contentDescription = "Settings",
                            tint = colors.text2,
                        )
                    }
                    Box {
                        IconButton(onClick = { overflowOpen = true }, modifier = Modifier.size(40.dp)) {
                            Text("⋮", color = colors.text2, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Add ROM Folder") },
                                onClick = {
                                    overflowOpen = false
                                    onAddFolder()
                                },
                            )
                            if (viewModel.folders.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Manage Folders (${viewModel.folders.size})") },
                                    onClick = {
                                        overflowOpen = false
                                        showFolders = !showFolders
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Download Covers") },
                                onClick = {
                                    overflowOpen = false
                                    viewModel.fetchMissingCovers(manual = true) { downloaded, missingCount, networkFailures ->
                                        val message = when {
                                            downloaded > 0 -> "Downloaded $downloaded cover(s)"
                                            networkFailures > 0 && networkFailures == missingCount -> "Cover download failed (network)"
                                            missingCount == 0 -> "All covers present"
                                            else -> "No covers matched"
                                        }
                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Rescan Library") },
                                onClick = {
                                    overflowOpen = false
                                    viewModel.rescan()
                                },
                            )
                        }
                    }
                }
            }

            WatermelonRowSeparator()

            // Managed Folders Expansion
            if (showFolders && viewModel.folders.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    viewModel.folders.forEach { folder ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                folderLabel(folder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { viewModel.removeFolder(folder) }) {
                                Text("Remove", color = colors.red)
                            }
                        }
                    }
                }
                WatermelonRowSeparator()
            }

            // Filter Chips Row
            FilterChipsRow(selected = selectedFilter, onSelect = { selectedFilter = it })

            Box(Modifier.fillMaxSize()) {
                when {
                    viewModel.folders.isEmpty() -> EmptyFoldersState(onAddFolder = onAddFolder)
                    viewModel.scanning && viewModel.games.isEmpty() ->
                        CircularProgressIndicator(Modifier.align(Alignment.Center), color = colors.green)
                    sortedGames.isEmpty() -> EmptyState(stringResource(R.string.omni_empty_no_games))
                    viewMode == ViewMode.COVERS -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(115.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Section 1: Continue playing header & horizontal row
                        if (recentEntries.isNotEmpty() && !searchOpen && selectedFilter == OmniFilter.ALL) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                WatermelonSectionLabel("Continue playing")
                            }
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(recentEntries, key = { "recent-${it.uri}" }) { entry ->
                                        val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
                                        val game = gamesMap[resolved.gameId]
                                        val stats = playStatsMap[resolved.gameId]
                                        val displayTitle = cleanRomTitle(game?.title ?: entry.title)

                                        ContinuePlayingCard(
                                            entry = entry,
                                            displayTitle = displayTitle,
                                            game = game,
                                            stats = stats,
                                            coverRevision = effectiveCoverRevision,
                                            onClick = { onLaunch(entry) },
                                            onLongClick = {
                                                if (entry.core == CoreId.GBA) {
                                                    val g = game ?: Game(
                                                        id = resolved.gameId,
                                                        title = resolved.baseName,
                                                        platform = resolved.platform ?: Platform.GBA,
                                                        uri = entry.uri.toString(),
                                                        fileName = entry.name,
                                                        patchUri = entry.patch?.toString(),
                                                    )
                                                    agbaApp.library.upsert(g)
                                                    selectedActionEntry = entry
                                                    selectedActionGame = g
                                                } else {
                                                    selectedNonGbaEntry = entry
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        // Section 2: All games section header + sort pills + count
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                WatermelonSectionLabel("All games", modifier = Modifier.weight(1f))

                                SortPill("A-Z ↑", selected = sortMode == OmniSortMode.ALPHA) { sortMode = OmniSortMode.ALPHA }
                                Spacer(Modifier.width(6.dp))
                                SortPill("RECENT", selected = sortMode == OmniSortMode.RECENT) { sortMode = OmniSortMode.RECENT }
                                Spacer(Modifier.width(6.dp))
                                SortPill("MOST PLAYED", selected = sortMode == OmniSortMode.MOST_PLAYED) { sortMode = OmniSortMode.MOST_PLAYED }

                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "${sortedGames.size} games",
                                    color = colors.text3,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }

                        // Section 3: Game Grid Cards
                        items(sortedGames, key = { it.uri.toString() }) { entry ->
                            val isGba = entry.core == CoreId.GBA
                            val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
                            val existingGame = if (isGba) gamesMap[resolved.gameId] else null
                            val isFav = isFavorite(resolved.gameId)
                            val displayTitle = cleanRomTitle(existingGame?.title ?: entry.title)

                            GameGridCard(
                                entry = entry,
                                displayTitle = displayTitle,
                                game = existingGame,
                                coverRevision = effectiveCoverRevision,
                                isFavorite = isFav,
                                playTimeMs = playStatsMap[resolved.gameId]?.playTimeMs ?: 0L,
                                onClick = { onLaunch(entry) },
                                onLongClick = {
                                    if (isGba) {
                                        val g = existingGame ?: Game(
                                            id = resolved.gameId,
                                            title = resolved.baseName,
                                            platform = resolved.platform ?: Platform.GBA,
                                            uri = entry.uri.toString(),
                                            fileName = entry.name,
                                            patchUri = entry.patch?.toString(),
                                        )
                                        agbaApp.library.upsert(g)
                                        selectedActionEntry = entry
                                        selectedActionGame = g
                                    } else {
                                        selectedNonGbaEntry = entry
                                    }
                                },
                            )
                        }
                    }
                    else -> LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Section 1: Continue playing
                        if (recentEntries.isNotEmpty() && !searchOpen && selectedFilter == OmniFilter.ALL) {
                            item {
                                WatermelonSectionLabel("Continue playing")
                            }
                            item {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(recentEntries, key = { "recent-${it.uri}" }) { entry ->
                                        val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
                                        val game = gamesMap[resolved.gameId]
                                        val stats = playStatsMap[resolved.gameId]
                                        val displayTitle = cleanRomTitle(game?.title ?: entry.title)

                                        ContinuePlayingCard(
                                            entry = entry,
                                            displayTitle = displayTitle,
                                            game = game,
                                            stats = stats,
                                            coverRevision = effectiveCoverRevision,
                                            onClick = { onLaunch(entry) },
                                            onLongClick = {
                                                if (entry.core == CoreId.GBA) {
                                                    val g = game ?: Game(
                                                        id = resolved.gameId,
                                                        title = resolved.baseName,
                                                        platform = resolved.platform ?: Platform.GBA,
                                                        uri = entry.uri.toString(),
                                                        fileName = entry.name,
                                                        patchUri = entry.patch?.toString(),
                                                    )
                                                    agbaApp.library.upsert(g)
                                                    selectedActionEntry = entry
                                                    selectedActionGame = g
                                                } else {
                                                    selectedNonGbaEntry = entry
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        // Section 2: All games header + sort pills + count
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                WatermelonSectionLabel("All games", modifier = Modifier.weight(1f))

                                SortPill("A-Z ↑", selected = sortMode == OmniSortMode.ALPHA) { sortMode = OmniSortMode.ALPHA }
                                Spacer(Modifier.width(6.dp))
                                SortPill("RECENT", selected = sortMode == OmniSortMode.RECENT) { sortMode = OmniSortMode.RECENT }
                                Spacer(Modifier.width(6.dp))
                                SortPill("MOST PLAYED", selected = sortMode == OmniSortMode.MOST_PLAYED) { sortMode = OmniSortMode.MOST_PLAYED }

                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "${sortedGames.size} games",
                                    color = colors.text3,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }

                        // Section 3: Game List Rows
                        items(sortedGames, key = { it.uri.toString() }) { entry ->
                            val isGba = entry.core == CoreId.GBA
                            val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
                            val existingGame = if (isGba) gamesMap[resolved.gameId] else null
                            val isFav = isFavorite(resolved.gameId)
                            val displayTitle = cleanRomTitle(existingGame?.title ?: entry.title)

                            GameRow(
                                entry = entry,
                                displayTitle = displayTitle,
                                game = existingGame,
                                coverRevision = effectiveCoverRevision,
                                isFavorite = isFav,
                                playTimeMs = playStatsMap[resolved.gameId]?.playTimeMs ?: 0L,
                                onClick = { onLaunch(entry) },
                                onLongClick = {
                                    if (isGba) {
                                        val g = existingGame ?: Game(
                                            id = resolved.gameId,
                                            title = resolved.baseName,
                                            platform = resolved.platform ?: Platform.GBA,
                                            uri = entry.uri.toString(),
                                            fileName = entry.name,
                                            patchUri = entry.patch?.toString(),
                                        )
                                        agbaApp.library.upsert(g)
                                        selectedActionEntry = entry
                                        selectedActionGame = g
                                    } else {
                                        selectedNonGbaEntry = entry
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // Unified Options Dialog for ROMs (GBA, DS & GameCube)
    selectedActionGame?.let { game ->
        val entry = selectedActionEntry
        if (entry != null) {
            val hasCover = agbaApp.library.coverFile(game.id).exists()
            val fav = isFavorite(game.id)
            val hasCustomTitle = agbaApp.library.hasCustomTitle(game.id)
            val displayTitle = if (hasCustomTitle) game.title else cleanRomTitle(game.title)
            val ptMs = playStatsMap[game.id]?.playTimeMs ?: 0L
            RomActionsMenu(
                entry = entry,
                game = game,
                coverRevision = effectiveCoverRevision,
                displayTitle = displayTitle,
                hasCover = hasCover,
                isFavorite = fav,
                playTimeMs = ptMs,
                games = viewModel.games,
                onDismiss = {
                    selectedActionGame = null
                    selectedActionEntry = null
                },
                onLaunch = onLaunch,
                onPickCover = onPickCover,
                onRemoveCover = onRemoveCover,
                onShortcut = onShortcut,
                onCheats = onCheats,
                onImportSave = onImportSave,
                onExportSave = onExportSave,
                onRename = { renameGameTarget = it },
                onToggleFavorite = {
                    onToggleFavorite(it)
                    favoritesRevision++
                },
            )
        }
    }

    selectedNonGbaEntry?.let { entry ->
        val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
        val gameId = resolved.gameId
        val baseName = entry.name.substringBeforeLast('.', entry.name)
        val game = Game(
            id = gameId,
            title = baseName,
            platform = resolved.platform ?: Platform.GBA,
            uri = entry.uri.toString(),
            fileName = entry.name,
            patchUri = entry.patch?.toString(),
        )
        val hasCover = agbaApp.library.coverFile(gameId).exists()
        val fav = isFavorite(gameId)
        val hasCustomTitle = agbaApp.library.hasCustomTitle(gameId)
        val displayTitle = if (hasCustomTitle) cleanRomTitle(agbaApp.library.find(gameId)?.title ?: entry.title) else cleanRomTitle(entry.title)
        val ptMs = playStatsMap[resolved.gameId]?.playTimeMs ?: 0L
        RomActionsMenu(
            entry = entry,
            game = game,
            coverRevision = effectiveCoverRevision,
            displayTitle = displayTitle,
            hasCover = hasCover,
            isFavorite = fav,
            playTimeMs = ptMs,
            games = viewModel.games,
            onDismiss = { selectedNonGbaEntry = null },
            onLaunch = onLaunch,
            onPickCover = onPickCover,
            onRemoveCover = onRemoveCover,
            onShortcut = {},
            onCheats = {},
            onImportSave = {},
            onExportSave = {},
            onRename = { renameGameTarget = it },
            onToggleFavorite = {
                onToggleFavorite(it)
                favoritesRevision++
            },
            onEditCoverSpec = { coverEditEntry = it },
            onRevertCover = { e, g ->
                CoverSpecStore.clear(context, e.uri.toString())
                onRemoveCover(g)
                coverSpecsRevision++
            },
        )
    }

    // Rename Dialog
    renameGameTarget?.let { game ->
        val hasCustom = agbaApp.library.hasCustomTitle(game.id)
        RenameDialog(
            game = game,
            hasCustomTitle = hasCustom,
            onDismiss = { renameGameTarget = null },
            onConfirm = { newTitle ->
                renameGameTarget = null
                onRename(game, newTitle)
            },
        )
    }

    coverEditEntry?.let { entry ->
        val bannerBmp by produceState<Bitmap?>(null, entry.uri) {
            value = if (entry.core == CoreId.DS) withContext(Dispatchers.IO) { DsRomIconExtractor.getRomIcon(context, entry.uri) } else null
        }
        val bannerTemplate = remember(entry.uri.toString(), bannerBmp) {
            bannerBmp?.let { templateFromBitmap("ROM Banner", it) }
        }
        CoverEditorDialog(
            title = entry.title,
            initial = CoverSpecStore.load(context, entry.uri.toString()),
            defaultPresetId = if (entry.core == CoreId.GBA) "pokeball" else "solid_minimal",
            bannerTemplate = bannerTemplate,
            onDismiss = { coverEditEntry = null },
            onSave = { spec ->
                CoverSpecStore.save(context, entry.uri.toString(), spec)
                coverSpecsRevision++
                coverEditEntry = null
            },
            onRevert = {
                CoverSpecStore.clear(context, entry.uri.toString())
                coverSpecsRevision++
                coverEditEntry = null
            }
        )
    }
}

@Composable
private fun RomActionsMenu(
    entry: RomEntry,
    game: Game,
    coverRevision: Int,
    displayTitle: String,
    hasCover: Boolean,
    isFavorite: Boolean,
    playTimeMs: Long,
    games: List<RomEntry>,
    onDismiss: () -> Unit,
    onLaunch: (RomEntry) -> Unit,
    onPickCover: (Game) -> Unit,
    onRemoveCover: (Game) -> Unit,
    onShortcut: (Game) -> Unit,
    onCheats: (Game) -> Unit,
    onImportSave: (Game) -> Unit,
    onExportSave: (Game) -> Unit,
    onRename: (Game) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onEditCoverSpec: (RomEntry) -> Unit,
    onRevertCover: (RomEntry, Game) -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = watermelon
    val isGba = entry.core == CoreId.GBA
    val isDs = entry.core == CoreId.DS
    val platformLabel = when (entry.core) {
        CoreId.DS -> "DS"
        CoreId.GBA -> "GBA"
        CoreId.GC -> "GC"
    }
    val playtimeText = if (playTimeMs > 0) " · " + formatPlayDuration(playTimeMs) else ""
    val sublabel = "$platformLabel$playtimeText"

    val saveImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val success = me.magnum.melonds.core.DsOmniBridge.importSave(context, entry.uri, uri)
                Toast.makeText(context, if (success) "Save imported successfully" else "Save import failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(17.dp),
            color = colors.surface,
            shadowElevation = 22.dp,
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                // Header Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(9.dp)),
                    ) {
                        RomArtThumbnail(entry, game, coverRevision, displayTitle)
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            fontFamily = SpaceGrotesk,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 18.sp,
                        )
                        Text(
                            text = sublabel,
                            fontSize = 9.5.sp,
                            color = colors.text3,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
                Spacer(Modifier.height(6.dp))

                // 1. Play Game
                RomActionRow(
                    icon = dev.neofodere.agba.R.drawable.ic_play,
                    label = "Play Game",
                    colors = colors,
                    onClick = {
                        onDismiss()
                        onLaunch(entry)
                    },
                )
                // 2. Favorites
                RomActionRow(
                    icon = if (isFavorite) dev.neofodere.agba.R.drawable.ic_star_filled else dev.neofodere.agba.R.drawable.ic_star,
                    iconTint = if (isFavorite) WatermelonColors.favoriteStar else colors.text2,
                    label = if (isFavorite) "Remove from favorites" else "Add to favorites",
                    colors = colors,
                    onClick = {
                        onDismiss()
                        onToggleFavorite(game.id)
                    },
                )
                if (isDs) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_settings,
                        label = "ROM Config & Details",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            coroutineScope.launch {
                                me.magnum.melonds.core.DsOmniBridge.openRomDetails(context, entry.uri)
                            }
                        },
                    )
                }
                if (isDs) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_link,
                        label = "Link two saves (same game)",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            coroutineScope.launch {
                                me.magnum.melonds.core.DsOmniBridge.playWithClone(context, entry.uri, false)
                            }
                        },
                    )
                }
                if (isDs) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_swap,
                        label = "Trade using two games or saves",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            coroutineScope.launch {
                                me.magnum.melonds.core.DsOmniBridge.playWithClone(context, entry.uri, true)
                            }
                        },
                    )
                }
                // 6. Send save file
                if (isGba || isDs) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_save,
                        label = "Send save file",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            if (isGba) {
                                onExportSave(game)
                            } else if (isDs) {
                                coroutineScope.launch {
                                    me.magnum.melonds.core.DsOmniBridge.shareSave(context, entry.uri)
                                }
                            }
                        },
                    )
                }
                // 7. Import save file
                if (isGba || isDs) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_load,
                        label = "Import save file",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            if (isGba) {
                                onImportSave(game)
                            } else if (isDs) {
                                saveImportLauncher.launch(arrayOf("*/*"))
                            }
                        },
                    )
                }
                // 8. Rename Game (all)
                RomActionRow(
                    icon = dev.neofodere.agba.R.drawable.ic_code,
                    label = "Rename Game",
                    colors = colors,
                    onClick = {
                        onDismiss()
                        onRename(game)
                    },
                )
                // 9. Set Custom Cover / Remove Custom Cover
                RomActionRow(
                    icon = dev.neofodere.agba.R.drawable.ic_palette,
                    label = "Set Custom Cover",
                    colors = colors,
                    onClick = {
                        onDismiss()
                        onPickCover(game)
                    },
                )
                RomActionRow(
                    icon = dev.neofodere.agba.R.drawable.ic_palette,
                    label = "Edit Cover Art",
                    colors = colors,
                    onClick = {
                        onDismiss()
                        onEditCoverSpec(entry)
                    },
                )
                if (hasCover) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_close,
                        label = "Remove Downloaded Cover",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            onRemoveCover(game)
                        },
                    )
                }
                val specLoaded = CoverSpecStore.load(context, entry.uri.toString())
                if (specLoaded != null) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_palette,
                        label = "Revert to Default Cover",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            onRevertCover(entry, game)
                        },
                    )
                }
                // 10. Add to Home Screen (GBA only)
                if (isGba) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_folder,
                        label = "Add to Home Screen",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            onShortcut(game)
                        },
                    )
                }
                // 11. Cheats (GBA only)
                if (isGba) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_code,
                        label = "Cheats",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            onCheats(game)
                        },
                    )
                }
                // 12. Link Local (core != GC)
                if (entry.core != CoreId.GC) {
                    RomActionRow(
                        icon = dev.neofodere.agba.R.drawable.ic_link,
                        label = "Link Local",
                        colors = colors,
                        onClick = {
                            onDismiss()
                            context.startActivity(dsMultiplayerIntent(context, entry, games))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiplayerPillButton(onClick: () -> Unit) {
    val colors = watermelon
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface2)
            .clickable(onClick = onClick)
            .padding(start = 5.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFF1C1F26))
                .border(1.dp, Color(0xFF2E3440), RoundedCornerShape(11.dp))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(dev.neofodere.agba.R.drawable.ic_link),
                contentDescription = null,
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(13.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = "Multiplayer",
            color = colors.text,
            fontFamily = SpaceGrotesk,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun RomActionRow(
    @DrawableRes icon: Int,
    label: String,
    colors: WatermelonColors,
    iconTint: Color = colors.text2,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            color = colors.text,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun FilterChipsRow(selected: OmniFilter, onSelect: (OmniFilter) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OmniFilter.entries.forEach { filter ->
            val label = when (filter) {
                OmniFilter.ALL -> "ALL"
                OmniFilter.FAVORITES -> "★ FAVORITES"
                OmniFilter.GBA -> "GBA"
                OmniFilter.DS -> "DS"
                OmniFilter.GAMECUBE -> "GAMECUBE"
            }
            val active = selected == filter
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (active) Color(0xFF0284C7) else watermelon.surface2)
                    .clickable { onSelect(filter) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    text = label,
                    color = if (active) Color.White else watermelon.text,
                    fontFamily = SpaceGrotesk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SortPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = watermelon
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.green else colors.surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else colors.text2,
            fontFamily = SpaceGrotesk,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

fun shortPlatformBadge(entry: RomEntry): String {
    val ext = (entry.innerExtension ?: entry.name.substringAfterLast('.', "")).lowercase()
    return when {
        ext == "gb" -> "GB"
        ext == "gbc" -> "GBC"
        entry.core == CoreId.GBA -> "GBA"
        entry.core == CoreId.DS -> "DS"
        entry.core == CoreId.GC -> "GC"
        else -> entry.core.label
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinuePlayingCard(
    entry: RomEntry,
    displayTitle: String,
    game: Game?,
    stats: PlayStats?,
    coverRevision: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val agbaApp = remember { context.app }
    val colors = watermelon

    Column(
        modifier = Modifier
            .width(120.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(1.dp, Color(0xFF232730), RoundedCornerShape(14.dp)),
        ) {
            RomArtThumbnail(entry = entry, game = game, coverRevision = coverRevision, title = displayTitle)
            PlatformBadge(
                text = shortPlatformBadge(entry),
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(dev.neofodere.agba.R.drawable.ic_play),
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = displayTitle,
            color = colors.text,
            fontFamily = SpaceGrotesk,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatLastPlayed(stats?.lastPlayedMs ?: 0L),
            color = colors.text3,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameGridCard(
    entry: RomEntry,
    displayTitle: String,
    game: Game?,
    coverRevision: Int,
    isFavorite: Boolean,
    playTimeMs: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = watermelon

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(DsBoxArtAspectRatio)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, Color(0xFF232730), RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        RomArtThumbnail(entry = entry, game = game, coverRevision = coverRevision, title = displayTitle)

        PlatformBadge(
            text = shortPlatformBadge(entry),
            modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
        )

        if (isFavorite) {
            Text(
                text = "★",
                color = Color(0xFFFFD23F),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                text = displayTitle,
                color = Color.White,
                fontFamily = SpaceGrotesk,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (playTimeMs > 0L) {
                Text(
                    text = formatPlayDuration(playTimeMs),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 9.sp,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameRow(
    entry: RomEntry,
    displayTitle: String,
    game: Game?,
    coverRevision: Int,
    isFavorite: Boolean,
    playTimeMs: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = watermelon

    WatermelonCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface2)
            ) {
                RomArtThumbnail(entry = entry, game = game, coverRevision = coverRevision, title = displayTitle)
                PlatformBadge(
                    text = shortPlatformBadge(entry),
                    modifier = Modifier.align(Alignment.TopStart).padding(3.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isFavorite) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "★",
                            color = Color(0xFFFFD23F),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text(
                    if (playTimeMs > 0L) formatPlayDuration(playTimeMs) else entry.core.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.text2,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                entry.name.substringAfterLast('.', "").uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.green,
            )
        }
    }
}

@Composable
private fun PlatformBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 8.sp,
            lineHeight = 10.sp,
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun RomArtThumbnail(entry: RomEntry, game: Game?, coverRevision: Int, title: String) {
    val context = LocalContext.current
    val agbaApp = remember { context.app }
    val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
    val customCoverFile = remember(resolved.gameId, coverRevision) { agbaApp.library.coverFile(resolved.gameId) }
    val hasCustomCover = customCoverFile.exists()

    val defaultTplId = if (entry.core == CoreId.DS) "pokeball_ds" else "pixel_cartridge"
    val defaultSpec = me.magnum.melonds.multiplayer.CoverSpec(
        templateId = defaultTplId,
        pixels = null,
        palette = me.magnum.melonds.multiplayer.builtinPixelTemplate(defaultTplId).palette,
        background = "solid",
        bg1 = 0xFF1E1D24L,
        bg2 = 0xFF38BDF8L,
        offsetX = 0f,
        offsetY = 0f,
        scale = 1f,
        label = null
    )

    val spec = remember(entry.uri.toString(), coverRevision) { CoverSpecStore.load(context, entry.uri.toString()) }
    if (spec != null) {
        CoverSpecArt(spec, Modifier.fillMaxSize())
    } else if (hasCustomCover) {
        val coverBitmap by produceState<Bitmap?>(null, resolved.gameId, coverRevision) {
            value = withContext(Dispatchers.IO) { agbaApp.library.loadCover(resolved.gameId, 300) }
        }
        val bmp = coverBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            CoverSpecArt(defaultSpec, Modifier.fillMaxSize())
        }
    } else if (entry.core == CoreId.DS) {
        val dsIconBitmap by produceState<Bitmap?>(null, entry.uri) {
            value = withContext(Dispatchers.IO) { DsRomIconExtractor.getRomIcon(context, entry.uri) }
        }
        val dsBmp = dsIconBitmap
        if (dsBmp != null) {
            Image(
                bitmap = dsBmp.asImageBitmap(),
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None,
            )
        } else {
            CoverSpecArt(defaultSpec, Modifier.fillMaxSize())
        }
    } else if (game != null) {
        val coverBitmap by produceState<Bitmap?>(null, game.id, coverRevision) {
            value = withContext(Dispatchers.IO) { agbaApp.library.loadCover(game.id, 300) }
        }
        val bmp = coverBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            CoverSpecArt(defaultSpec, Modifier.fillMaxSize())
        }
    } else {
        CoverSpecArt(defaultSpec, Modifier.fillMaxSize())
    }
}

@Composable
private fun CorePlaceholderBadge(text: String, bgColor: Color, textColor: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = textColor,
            fontFamily = SpaceGrotesk,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun EmptyFoldersState(onAddFolder: () -> Unit) {
    val colors = watermelon
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.omni_empty_no_folders),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.text2,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onAddFolder,
            colors = ButtonDefaults.buttonColors(containerColor = colors.green, contentColor = Color.Black),
        ) {
            Text(stringResource(R.string.omni_add_folder))
        }
    }
}

@Composable
private fun EmptyState(message: String) {
    val colors = watermelon
    Text(
        message,
        style = MaterialTheme.typography.bodyLarge,
        color = colors.text2,
        modifier = Modifier.padding(24.dp),
    )
}

private fun formatPlayDuration(ms: Long): String {
    if (ms <= 0L) return "Not played"
    val totalMinutes = ms / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L -> "%dh %02dm".format(hours, minutes)
        minutes >= 1L -> "${minutes}m"
        else -> "<1m"
    }
}

private fun formatLastPlayed(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Not played"
    val diff = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 2L -> "Just now"
        minutes < 60L -> "Last played ${minutes}m ago"
        hours < 24L -> "Last played ${hours}h ago"
        else -> "Last played ${days}d ago"
    }
}

/** Turns a folder's tree URI into something readable, e.g. "primary:ROMs/GBA" -> "ROMs/GBA". */
private fun folderLabel(folder: String): String {
    val path = Uri.parse(folder).lastPathSegment ?: return folder
    return path.substringAfter(':', path).ifBlank { path }
}

private fun dsMultiplayerIntent(context: Context, entry: RomEntry, games: List<RomEntry>): Intent {
    val gba = games.filter { it.core == CoreId.GBA }
    val ds = games.filter { it.core == CoreId.DS }
    fun patchOf(e: RomEntry): String {
        val n = e.patchName?.lowercase() ?: return ""
        return if (n.endsWith(".ips") || n.endsWith(".ups")) e.patch?.toString().orEmpty() else ""
    }
    fun coverPathOf(e: RomEntry): String {
        val f = context.app.library.coverFile(GameIdResolver.resolve(e.name, e.innerExtension).gameId)
        return if (f.exists()) f.absolutePath else ""
    }
    return Intent(context, me.magnum.melonds.multiplayer.MultiplayerActivity::class.java)
        .putExtra("rom_uri", entry.uri.toString())
        .putExtra("core", entry.core.name)
        .putExtra("rom_title", entry.title)
        .putExtra("rom_name", entry.name)
        .putExtra("inner_extension", entry.innerExtension)
        .putExtra("patch_uri", patchOf(entry))
        .putStringArrayListExtra("gba_titles", ArrayList(gba.map { it.title }))
        .putStringArrayListExtra("gba_uris", ArrayList(gba.map { it.uri.toString() }))
        .putStringArrayListExtra("gba_names", ArrayList(gba.map { it.name }))
        .putStringArrayListExtra("gba_inners", ArrayList(gba.map { it.innerExtension.orEmpty() }))
        .putStringArrayListExtra("gba_patches", ArrayList(gba.map { patchOf(it) }))
        .putStringArrayListExtra("gba_covers", ArrayList(gba.map { coverPathOf(it) }))
        .putStringArrayListExtra("ds_titles", ArrayList(ds.map { it.title }))
        .putStringArrayListExtra("ds_uris", ArrayList(ds.map { it.uri.toString() }))
        .putStringArrayListExtra("ds_names", ArrayList(ds.map { it.name }))
}
