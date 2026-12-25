package com.khais42x.pocketlink.omni.library

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.khais42x.pocketlink.omni.R
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry

@Composable
fun LibraryScreen(
    viewModel: ShellViewModel,
    onAddFolder: () -> Unit,
    onLaunch: (RomEntry) -> Unit,
    onOpenGbaHub: () -> Unit,
) {
    var showFolders by remember { mutableStateOf(false) }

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
                OutlinedButton(onClick = onOpenGbaHub, modifier = Modifier.padding(end = 6.dp)) {
                    Text("GBA Hub")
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
                    else -> LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(viewModel.visibleGames, key = { it.uri.toString() }) { entry ->
                            GameRow(entry, onClick = { onLaunch(entry) })
                        }
                    }
                }
            }
        }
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

@Composable
private fun GameRow(entry: RomEntry, onClick: () -> Unit) {
    val ready = CoreRegistry.isInstalled(entry.core)
    Card(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (ready) entry.core.label else stringResource(R.string.omni_core_coming, entry.core.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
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
