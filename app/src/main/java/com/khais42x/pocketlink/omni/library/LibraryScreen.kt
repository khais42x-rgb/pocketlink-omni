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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.khais42x.pocketlink.omni.ui.WatermelonCard
import com.khais42x.pocketlink.omni.ui.WatermelonSectionLabel
import com.khais42x.pocketlink.omni.ui.watermelon
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.GameIdResolver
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
    val colors = watermelon
    var showFolders by remember { mutableStateOf(false) }
    var selectedActionEntry by remember { mutableStateOf<RomEntry?>(null) }
    var selectedActionGame by remember { mutableStateOf<Game?>(null) }
    var renameGameTarget by remember { mutableStateOf<Game?>(null) }
    var showMultiplayerDialog by remember { mutableStateOf(false) }
    var coverRevision by remember { mutableIntStateOf(0) }

    val agbaApp = remember { context.app }
    var viewMode by remember { mutableStateOf(agbaApp.settings.viewMode) }
    val agbaLibViewModel = remember { LibraryViewModel(context.applicationContext as android.app.Application) }

    // Load cached GBA library records asynchronously off UI thread
    val gamesMap by produceState<Map<String, Game>>(
        initialValue = emptyMap(),
        key1 = viewModel.scanning,
        key2 = coverRevision,
    ) {
        value = withContext(Dispatchers.IO) {
            agbaApp.library.cachedGames().associateBy { it.id }
        }
    }

    Scaffold(
        containerColor = colors.bg,
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .background(colors.bg),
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
                    fontWeight = FontWeight.Bold,
                    color = colors.text,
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
                        tint = colors.text,
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        painter = painterResource(dev.neofodere.agba.R.drawable.ic_settings),
                        contentDescription = "Settings",
                        tint = colors.text,
                    )
                }
                TextButton(onClick = viewModel::rescan, enabled = !viewModel.scanning) {
                    Text(stringResource(R.string.omni_rescan), color = colors.green)
                }
                Button(
                    onClick = onAddFolder,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.green, contentColor = Color.Black),
                ) {
                    Text(stringResource(R.string.omni_add_folder))
                }
            }

            if (viewModel.folders.isNotEmpty()) {
                Text(
                    stringResource(R.string.omni_folder_summary, viewModel.folders.size, viewModel.games.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.text2,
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
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { viewModel.removeFolder(folder) }) {
                                Text(stringResource(R.string.omni_remove), color = colors.red)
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
                        CircularProgressIndicator(Modifier.align(Alignment.Center), color = colors.green)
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
                            val resolved = if (isGba) GameIdResolver.resolve(entry.name, entry.innerExtension) else null
                            val existingGame = resolved?.let { gamesMap[it.gameId] }

                            GameGridCard(
                                entry = entry,
                                displayTitle = existingGame?.title ?: entry.title,
                                game = existingGame,
                                coverRevision = coverRevision,
                                onClick = { onLaunch(entry) },
                                onLongClick = {
                                    if (isGba && resolved != null) {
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
                            val resolved = if (isGba) GameIdResolver.resolve(entry.name, entry.innerExtension) else null
                            val existingGame = resolved?.let { gamesMap[it.gameId] }

                            GameRow(
                                entry = entry,
                                displayTitle = existingGame?.title ?: entry.title,
                                game = existingGame,
                                coverRevision = coverRevision,
                                onClick = { onLaunch(entry) },
                                onLongClick = {
                                    if (isGba && resolved != null) {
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
                coverRevision++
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
                coverRevision++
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
    val colors = watermelon
    val options: List<CoreId?> = listOf(null) + CoreId.entries
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options) { option ->
            val label = option?.label ?: stringResource(R.string.omni_filter_all)
            if (option == selected) {
                Button(
                    onClick = { onSelect(option) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.green, contentColor = Color.Black),
                ) { Text(label) }
            } else {
                OutlinedButton(onClick = { onSelect(option) }) { Text(label, color = colors.text) }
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
    coverRevision: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val agbaApp = remember { context.app }
    val colors = watermelon

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(15.dp))
            .background(colors.surface)
            .border(1.dp, colors.line, RoundedCornerShape(15.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        if (game != null) {
            val coverBitmap by produceState<Bitmap?>(null, game.id, coverRevision) {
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
                ConsoleCover(game.platform)
            }
        } else if (entry.core == CoreId.DS) {
            CorePlaceholderBadge("DS", colors.surface2, colors.green)
        } else if (entry.core == CoreId.GC) {
            CorePlaceholderBadge("GC", colors.surface2, colors.red)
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
    coverRevision: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val agbaApp = remember { context.app }
    val ready = CoreRegistry.isInstalled(entry.core)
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
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface2)
            ) {
                if (game != null) {
                    val coverBitmap by produceState<Bitmap?>(null, game.id, coverRevision) {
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
                } else if (entry.core == CoreId.DS) {
                    CorePlaceholderBadge("DS", colors.surface2, colors.green)
                } else if (entry.core == CoreId.GC) {
                    CorePlaceholderBadge("GC", colors.surface2, colors.red)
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
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (ready) entry.core.label else stringResource(R.string.omni_core_coming, entry.core.label),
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
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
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

/** Turns a folder's tree URI into something readable, e.g. "primary:ROMs/GBA" -> "ROMs/GBA". */
private fun folderLabel(folder: String): String {
    val path = Uri.parse(folder).lastPathSegment ?: return folder
    return path.substringAfter(':', path).ifBlank { path }
}
