package com.khais42x.pocketlink.omni

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry
import com.khais42x.pocketlink.omni.core.LaunchRequest
import com.khais42x.pocketlink.omni.library.LibraryScreen
import com.khais42x.pocketlink.omni.library.RomEntry
import com.khais42x.pocketlink.omni.library.ShellViewModel
import me.magnum.melonds.multiplayer.MultiplayerActivity
import com.khais42x.pocketlink.omni.ui.OmniTheme
import com.khais42x.pocketlink.omni.ui.SettingsHubActivity
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.GameIdResolver
import dev.neofodere.agba.settings.CheatsActivity
import dev.neofodere.agba.shortcut.ShortcutHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: ShellViewModel by viewModels()

    private var coverTargetGame: Game? = null
    private var saveTargetGame: Game? = null
    private var exportTargetGame: Game? = null
    private var pendingSaveImport by mutableStateOf<Pair<Game, Uri>?>(null)
    var coverRevision by mutableIntStateOf(0)
        private set

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            persistAccess(uri)
            viewModel.addFolder(uri)
        }
    }

    private val coverPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val game = coverTargetGame
        coverTargetGame = null
        if (uri != null && game != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                app.library.setCover(game.id, uri)
                runOnUiThread {
                    coverRevision++
                    viewModel.rescan()
                }
            }
        }
    }

    private val saveImportPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val game = saveTargetGame
        saveTargetGame = null
        if (uri != null && game != null) {
            if (app.states.saveFile(game.id).exists()) {
                pendingSaveImport = game to uri
            } else {
                performImportSave(game, uri)
            }
        }
    }

    private val saveExportPicker = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val game = exportTargetGame
        exportTargetGame = null
        if (uri != null && game != null) {
            exportSave(game, uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            OmniTheme {
                LibraryScreen(
                    viewModel = viewModel,
                    coverRevision = coverRevision,
                    onAddFolder = { folderPicker.launch(null) },
                    onLaunch = ::launch,
                    onOpenSettings = {
                        startActivity(SettingsHubActivity.intentFor(this))
                    },
                    onOpenMultiplayer = {
                        val gba = viewModel.games.filter { it.core == CoreId.GBA }
                        val ds = viewModel.games.filter { it.core == CoreId.DS }
                        fun patchOf(e: RomEntry): String {
                            val n = e.patchName?.lowercase() ?: return ""
                            return if (n.endsWith(".ips") || n.endsWith(".ups")) e.patch?.toString().orEmpty() else ""
                        }
                        fun coverPathOf(e: RomEntry): String {
                            val f = app.library.coverFile(GameIdResolver.resolve(e.name, e.innerExtension).gameId)
                            return if (f.exists()) f.absolutePath else ""
                        }
                        val intent = Intent(this, MultiplayerActivity::class.java)
                            .putStringArrayListExtra("gba_titles", ArrayList(gba.map { it.title }))
                            .putStringArrayListExtra("gba_uris", ArrayList(gba.map { it.uri.toString() }))
                            .putStringArrayListExtra("gba_names", ArrayList(gba.map { it.name }))
                            .putStringArrayListExtra("gba_inners", ArrayList(gba.map { it.innerExtension.orEmpty() }))
                            .putStringArrayListExtra("gba_patches", ArrayList(gba.map { patchOf(it) }))
                            .putStringArrayListExtra("gba_covers", ArrayList(gba.map { coverPathOf(it) }))
                            .putStringArrayListExtra("ds_titles", ArrayList(ds.map { it.title }))
                            .putStringArrayListExtra("ds_uris", ArrayList(ds.map { it.uri.toString() }))
                            .putStringArrayListExtra("ds_names", ArrayList(ds.map { it.name }))
                        startActivity(intent)
                    },
                    onPickCover = { game ->
                        coverTargetGame = game
                        coverPicker.launch(arrayOf("image/*"))
                    },
                    onRemoveCover = { game ->
                        app.library.removeCover(game.id)
                        coverRevision++
                        viewModel.rescan()
                    },
                    onShortcut = { game ->
                        val requested = ShortcutHelper.requestPin(this, game)
                        if (!requested) {
                            Toast.makeText(this, "Shortcuts unsupported on this launcher", Toast.LENGTH_LONG).show()
                        }
                    },
                    onCheats = { game ->
                        startActivity(CheatsActivity.intentFor(this, game.id))
                    },
                    onImportSave = { game ->
                        saveTargetGame = game
                        saveImportPicker.launch(arrayOf("application/octet-stream", "application/x-srm", "*/*"))
                    },
                    onExportSave = { game ->
                        exportTargetGame = game
                        val name = game.title.replace('/', '_').replace('\\', '_') + ".sav"
                        saveExportPicker.launch(name)
                    },
                    onRename = { game, newTitle ->
                        app.library.setTitle(game.id, newTitle)
                        viewModel.rescan()
                    },
                    onToggleFavorite = { gameId ->
                        toggleFavorite(gameId)
                        viewModel.rescan()
                    },
                    isFavorite = ::isFavorite,
                )

                pendingSaveImport?.let { (game, uri) ->
                    AlertDialog(
                        onDismissRequest = { pendingSaveImport = null },
                        title = { Text("Import Save") },
                        text = { Text("An existing save file was found for this game. Do you want to replace it?") },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingSaveImport = null
                                performImportSave(game, uri)
                            }) { Text("Replace") }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingSaveImport = null }) { Text("Cancel") }
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.rescan()
    }

    private fun launch(entry: RomEntry) {
        val core = CoreRegistry.find(entry.core)
        if (core == null) {
            Toast.makeText(this, getString(R.string.omni_core_not_ready, entry.core.label), Toast.LENGTH_SHORT).show()
            return
        }
        val request = LaunchRequest(
            rom = entry.uri,
            displayName = entry.name,
            innerExtension = entry.innerExtension,
            patch = entry.patch,
            patchName = entry.patchName,
        )

        if (entry.core == CoreId.GBA) {
            val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
            val existing = app.library.find(resolved.gameId)
            val game = if (existing != null) {
                existing.copy(
                    uri = entry.uri.toString(),
                    fileName = entry.name,
                    patchUri = entry.patch?.toString() ?: existing.patchUri,
                )
            } else {
                Game(
                    id = resolved.gameId,
                    title = resolved.baseName,
                    platform = resolved.platform ?: Platform.GBA,
                    uri = entry.uri.toString(),
                    fileName = entry.name,
                    patchUri = entry.patch?.toString(),
                )
            }
            app.library.upsert(game)
            app.library.recordPlayed(game.id)
        }

        startActivity(core.launchIntent(this, request))
    }

    private fun performImportSave(game: Game, uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            val success = runCatching {
                val target = app.states.saveFile(game.id)
                if (target.exists()) {
                    val backup = java.io.File(target.parentFile, "${game.id}_backup_${System.currentTimeMillis()}.sav.bak")
                    target.copyTo(backup, overwrite = true)
                }
                contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Could not open selected save")
            }.isSuccess
            runOnUiThread {
                Toast.makeText(
                    this@MainActivity,
                    if (success) "Save imported successfully (backup created)" else "Could not import save file",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun exportSave(game: Game, uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            val success = runCatching {
                val source = app.states.saveFile(game.id)
                if (!source.isFile) error("No save file found")
                contentResolver.openOutputStream(uri)?.use { output ->
                    source.inputStream().use { input -> input.copyTo(output) }
                } ?: error("Could not open destination")
            }.isSuccess
            runOnUiThread {
                Toast.makeText(
                    this@MainActivity,
                    if (success) "Save exported successfully" else "No save file found to export",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun isFavorite(gameId: String): Boolean {
        val prefs = getSharedPreferences("omni_favorites", Context.MODE_PRIVATE)
        return prefs.getBoolean(gameId, false)
    }

    private fun toggleFavorite(gameId: String) {
        val prefs = getSharedPreferences("omni_favorites", Context.MODE_PRIVATE)
        val current = prefs.getBoolean(gameId, false)
        prefs.edit().putBoolean(gameId, !current).apply()
    }

    /** Keeps access to the folder after restarts; saves next to the game need write access too. */
    private fun persistAccess(uri: Uri) {
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { contentResolver.takePersistableUriPermission(uri, readWrite) }
            .recoverCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
}
