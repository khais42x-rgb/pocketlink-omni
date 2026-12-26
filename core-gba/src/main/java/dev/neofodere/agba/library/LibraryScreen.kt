package dev.neofodere.agba.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.neofodere.agba.R
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.emulator.EmulatorActivity
import dev.neofodere.agba.settings.CheatsActivity
import dev.neofodere.agba.settings.Page
import dev.neofodere.agba.settings.SettingsActivity
import dev.neofodere.agba.shortcut.ShortcutHelper
import dev.neofodere.agba.ui.AgbaTheme
import dev.neofodere.agba.ui.ConsoleCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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

fun formatPlayDuration(ms: Long, notPlayed: String = "Not played"): String {
    if (ms <= 0L) return notPlayed
    val totalMinutes = ms / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L -> "%dh %02dm".format(hours, minutes)
        minutes >= 1L -> "${minutes}m"
        else -> "<1m"
    }
}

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
    Box(Modifier.fillMaxSize())
}

@Composable
fun GameActionsDialog(
    game: Game,
    hasCover: Boolean,
    isFavorite: Boolean = false,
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1D24),
        title = { Text(cleanRomTitle(game.title), color = Color(0xFFF6F5F3), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionRow(stringResource(R.string.play), onPlay)
                if (onToggleFavorite != null) {
                    ActionRow(if (isFavorite) "★ Remove from Favorites" else "★ Add to Favorites", onToggleFavorite)
                }
                ActionRow(stringResource(R.string.rename), onRename)
                ActionRow(stringResource(R.string.set_cover), onPickCover)
                if (hasCover) ActionRow(stringResource(R.string.remove_cover), onRemoveCover)
                ActionRow(stringResource(R.string.add_to_home), onShortcut)
                ActionRow(stringResource(R.string.cheats), onCheats)
                ActionRow(stringResource(R.string.import_save), onImportSave)
                ActionRow(stringResource(R.string.export_save), onExportSave)
                if (onMultiplayer != null) ActionRow(stringResource(R.string.multiplayer), onMultiplayer)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close), color = Color(0xFFB3B1BD)) } },
    )
}

@Composable
fun ActionRow(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color(0xFFF6F5F3),
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF2A2833))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
fun RenameDialog(
    game: Game,
    hasCustomTitle: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember { mutableStateOf(cleanRomTitle(game.title)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1D24),
        title = { Text(stringResource(R.string.rename), color = Color(0xFFF6F5F3)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text("Title", color = Color(0xFFB3B1BD)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasCustomTitle) {
                    TextButton(onClick = { onConfirm("") }) {
                        Text(stringResource(R.string.reset), color = Color(0xFFF44336))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(title) }) {
                Text(stringResource(R.string.save), color = Color(0xFF38BDF8))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = Color(0xFFB3B1BD))
            }
        },
    )
}

@Composable
fun MultiplayerDialog(
    viewModel: LibraryViewModel,
    onDismiss: () -> Unit,
) {
    val modes = listOf("OFF", "LOCAL", "REMOTE", "ONLINE")
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1D24),
        title = { Text(stringResource(R.string.multiplayer), color = Color(0xFFF6F5F3)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                modes.forEach { mode ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF2A2833))
                            .clickable {
                                viewModel.settings.linkMode = mode
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = viewModel.settings.linkMode == mode,
                            onClick = { viewModel.settings.linkMode = mode },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(mode, color = Color(0xFFF6F5F3), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close), color = Color(0xFFB3B1BD))
            }
        },
    )
}
