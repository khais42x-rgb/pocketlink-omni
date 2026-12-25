package com.khais42x.pocketlink.omni.library

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khais42x.pocketlink.omni.R
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.LibraryRepository
import dev.neofodere.agba.data.ViewMode
import dev.neofodere.agba.library.GameActionsDialog
import dev.neofodere.agba.library.LibraryViewModel
import dev.neofodere.agba.library.MultiplayerDialog
import dev.neofodere.agba.library.RenameDialog
import dev.neofodere.agba.ui.ConsoleCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(
    viewModel: ShellViewModel,
    onAddFolder: () -> Unit,
    onLaunch: (RomEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onPickCover: (Game) -> Unit,
    onRemoveCover: (Game) -> Unit,
    onShortcut: (Game) -> Unit,
    onCheats: (Game) -> Unit,
    onImportSave: (Game) -> Unit,
    onExportSave: (Game) -> Unit,
    onRename: (Game, String) -> Unit,
) {
    val context = LocalContext.current
    var showFolders by remember { mutableStateOf(false) }
    var selectedActionEntry by remember { mutableStateOf<RomEntry?>(null) }
    var selectedActionGame by remember { mutableStateOf<Game?>(null) }
    var renameGameTarget by remember { mutableStateOf<Game?>(null) }
    var showMultiplayerDialog by remember { mutableStateOf(false) }

    val agbaApp = remember { context.app }
    var viewMode by remember { mutableStateOf(agbaApp.settings.viewMode) }
    val agbaLibViewModel = remember { LibraryViewModel(context.applicationContext as android.app.Application) }

    Scaffold { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.omni_app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    viewMode = if (viewMode == ViewMode.COVERS) ViewMode.LIST else ViewMode.COVERS
                    agbaApp.settings.viewMode = viewMode
                }) {
                    Icon(
                        painter = painterResource(
                            if (viewMode == ViewMode.COVERS) dev.neofodere.agba.R.drawable.ic_view_list
                            else dev.neofodere.agba.R.drawable.ic_view_grid
                        ),
                        contentDescription = "Switch View",
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        painter = painterResource(dev.neofodere.agba.R.drawable.ic_settings),
                        contentDescription = "Settings",
                    )
                }
                TextButton(onClick = viewModel::rescan, enabled = !viewModel.scanning) {
                    Text(stringResource(R.string.omni_rescan))
                }
                Button(onClick = onAddFolder) {
                    Text(stringResource(R.string.omni_add_folder))
                }
            }

            if (viewModel.folders.isNotEmpty()) {
                Text(
                    stringResource(R.string.omni_folder_summary, viewModel.folders.size, viewModel.games.size),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .clickable { showFolders = !showFolders }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (showFolders) {
                    viewModel.folders.forEach { folder ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                folderLabel(folder),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { viewModel.removeFolder(folder) }) {
                                Text(stringResource(R.string.omni_remove))
                            }
                        }
                    }
                }
                FilterRow(selected = viewModel.filter, onSelect = { viewModel.filter = it })
            }

            Box(Modifier.fillMaxSize()) {
                when {
                    viewModel.folders.isEmpty() -> EmptyState(stringResource(R.string.omni_empty_no_folders))
                    viewModel.scanning && viewModel.games.isEmpty() ->
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    viewModel.visibleGames.isEmpty() -> EmptyState(stringResource(R.string.omni_empty_no_games))
                    viewMode == ViewMode.COVERS -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(120.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(viewModel.visibleGames, key = { it.uri.toString() }) { entry ->
                            val isGba = entry.core == CoreId.GBA
                            val game = if (isGba) {
                                val baseName = entry.name.substringBeforeLast('.', entry.name)
                                val gameId = LibraryRepository.gameId(Platform.GBA, baseName)
                                remember(entry.uri, viewModel.scanning) { agbaApp.library.find(gameId) }
                            } else null

                            GameGridCard(
                                entry = entry,
                                displayTitle = game?.title ?: entry.title,
                                game = game,
                                onClick = { onLaunch(entry) },
                                onLongClick = {
                                    if (isGba) {
                                        val baseName = entry.name.substringBeforeLast('.', entry.name)
                                        val gameId = LibraryRepository.gameId(Platform.GBA, baseName)
                                        val g = game ?: Game(
                                            id = gameId,
                                            title = baseName,
                                            platform = Platform.GBA,
                                            uri = entry.uri.toString(),
                                            fileName = entry.name,
                                            patchUri = entry.patch?.toString(),
                                        )
                                        agbaApp.library.upsert(g)
                                        selectedActionEntry = entry
                                        selectedActionGame = g
                                    }
                                },
                            )
                        }
                    }
                    else -> LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(viewModel.visibleGames, key = { it.uri.toString() }) { entry ->
                            val isGba = entry.core == CoreId.GBA
                            val game = if (isGba) {
                                val baseName = entry.name.substringBeforeLast('.', entry.name)
                                val gameId = LibraryRepository.gameId(Platform.GBA, baseName)
                                remember(entry.uri, viewModel.scanning) { agbaApp.library.find(gameId) }
                            } else null

                            GameRow(
                                entry = entry,
                                displayTitle = game?.title ?: entry.title,
                                game = game,
                                onClick = { onLaunch(entry) },
                                onLongClick = {
                                    if (isGba) {
                                        val baseName = entry.name.substringBeforeLast('.', entry.name)
                                        val gameId = LibraryRepository.gameId(Platform.GBA, baseName)
                                        val g = game ?: Game(
                                            id = gameId,
                                            title = baseName,
                                            platform = Platform.GBA,
                                            uri = entry.uri.toString(),
                                            fileName = entry.name,
                                            patchUri = entry.patch?.toString(),
                                        )
                                        agbaApp.library.upsert(g)
                                        selectedActionEntry = entry
                                        selectedActionGame = g
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // Per-game Options Dialog
    selectedActionGame?.let { game ->
        val hasCover = agbaApp.library.coverFile(game.id).exists()
        GameActionsDialog(
            game = game,
            hasCover = hasCover,
            onDismiss = {
                selectedActionGame = null
                selectedActionEntry = null
            },
            onPlay = {
                val entry = selectedActionEntry
                selectedActionGame = null
                selectedActionEntry = null
                if (entry != null) onLaunch(entry)
            },
            onPickCover = {
                selectedActionGame = null
                selectedActionEntry = null
                onPickCover(game)
            },
            onRename = {
                renameGameTarget = game
                selectedActionGame = null
                selectedActionEntry = null
            },
            onRemoveCover = {
                selectedActionGame = null
                selectedActionEntry = null
                onRemoveCover(game)
            },
            onShortcut = {
                selectedActionGame = null
                selectedActionEntry = null
                onShortcut(game)
            },
            onCheats = {
                selectedActionGame = null
                selectedActionEntry = null
                onCheats(game)
            },
            onImportSave = {
                selectedActionGame = null
                selectedActionEntry = null
                onImportSave(game)
            },
            onExportSave = {
                selectedActionGame = null
                selectedActionEntry = null
                onExportSave(game)
            },
            onMultiplayer = {
                selectedActionGame = null
                selectedActionEntry = null
                showMultiplayerDialog = true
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

    // Multiplayer Link Settings Dialog
    if (showMultiplayerDialog) {
        MultiplayerDialog(
            viewModel = agbaLibViewModel,
            onDismiss = { showMultiplayerDialog = false },
        )
    }
}

@Composable
private fun FilterRow(selected: CoreId?, onSelect: (CoreId?) -> Unit) {
    val options: List<CoreId?> = listOf(null) + CoreId.entries
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options) { option ->
            val label = option?.label ?: stringResource(R.string.omni_filter_all)
            if (option == selected) {
                Button(onClick = { onSelect(option) }) { Text(label) }
            } else {
                OutlinedButton(onClick = { onSelect(option) }) { Text(label) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameGridCard(
    entry: RomEntry,
    displayTitle: String,
    game: Game?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val agbaApp = remember { context.app }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(15.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(15.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        if (game != null) {
            val coverBitmap by produceState<Bitmap?>(null, game.id) {
                value = withContext(Dispatchers.IO) { agbaApp.library.loadCover(game.id, 400) }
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
                ConsoleCover(Platform.GBA)
            }
        } else {
            ConsoleCover(Platform.GBA)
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
        Text(
            text = displayTitle,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameRow(
    entry: RomEntry,
    displayTitle: String,
    game: Game?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val agbaApp = remember { context.app }
    val ready = CoreRegistry.isInstalled(entry.core)

    Card(
        Modifier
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
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                if (game != null) {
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
                        ConsoleCover(Platform.GBA)
                    }
                } else {
                    ConsoleCover(Platform.GBA)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (ready) entry.core.label else stringResource(R.string.omni_core_coming, entry.core.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                entry.name.substringAfterLast('.', "").uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun EmptyState(message: String) {
    Text(
        message,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(24.dp),
    )
}

/** Turns a folder's tree URI into something readable, e.g. "primary:ROMs/GBA" -> "ROMs/GBA". */
private fun folderLabel(folder: String): String {
    val path = Uri.parse(folder).lastPathSegment ?: return folder
    return path.substringAfter(':', path).ifBlank { path }
}
