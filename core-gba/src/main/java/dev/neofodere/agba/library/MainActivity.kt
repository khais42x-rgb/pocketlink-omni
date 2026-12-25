package dev.neofodere.agba.library

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.app
import dev.neofodere.agba.emulator.EmulatorActivity
import dev.neofodere.agba.settings.CheatsActivity
import dev.neofodere.agba.settings.Page
import dev.neofodere.agba.settings.SettingsActivity
import dev.neofodere.agba.BaseActivity
import dev.neofodere.agba.R
import dev.neofodere.agba.shortcut.ShortcutHelper
import dev.neofodere.agba.ui.AgbaTheme

class MainActivity : BaseActivity() {
    private val viewModel: LibraryViewModel by viewModels()
    private var coverTarget: Game? = null
    private var saveTarget: Game? = null
    private var exportTarget: Game? = null
    private var pendingSaveImport by mutableStateOf<Pair<Game, Uri>?>(null)

    private val saveImportPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val game = saveTarget
        saveTarget = null
        if (uri != null && game != null) {
            if (app.states.saveFile(game.id).exists()) pendingSaveImport = game to uri
            else importSave(game, uri)
        }
    }

    private val saveExportPicker = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val game = exportTarget
        exportTarget = null
        if (uri != null && game != null) exportSave(game, uri)
    }

    private val settingsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refresh()
    }

    private val coverPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val game = coverTarget
        if (uri != null && game != null) viewModel.setCover(game, uri)
        coverTarget = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) viewModel.refresh()
        setContent {
            AgbaTheme {
                LibraryScreen(
                    viewModel = viewModel,
                    onPlay = { startActivity(EmulatorActivity.intentFor(this, it.id)) },
                    onOpenSettings = { settingsLauncher.launch(SettingsActivity.intentFor(this)) },
                    onOpenRomFolders = { settingsLauncher.launch(SettingsActivity.intentFor(this, Page.ROM_FOLDERS)) },
                    onPickCover = {
                        coverTarget = it
                        coverPicker.launch(arrayOf("image/*"))
                    },
                    onShortcut = { game ->
                        val requested = ShortcutHelper.requestPin(this, game)
                        if (!requested) {
                            Toast.makeText(this, getString(R.string.shortcuts_unsupported), Toast.LENGTH_LONG).show()
                        }
                    },
                    onCheats = { startActivity(CheatsActivity.intentFor(this, it.id)) },
                    onImportSave = { game ->
                        saveTarget = game
                        saveImportPicker.launch(arrayOf("application/octet-stream", "application/x-srm", "*/*"))
                    },
                    onExportSave = { game ->
                        exportTarget = game
                        val name = game.title.replace('/', '_').replace(92.toChar(), '_') + ".sav"
                        saveExportPicker.launch(name)
                    },
                    onBackToOmni = { finish() },
                )
                pendingSaveImport?.let { (game, uri) ->
                    AlertDialog(
                        onDismissRequest = { pendingSaveImport = null },
                        title = { Text(stringResource(R.string.import_save)) },
                        text = { Text(stringResource(R.string.replace_save_confirm)) },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingSaveImport = null
                                importSave(game, uri)
                            }) { Text(stringResource(R.string.save)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingSaveImport = null }) { Text(stringResource(R.string.cancel)) }
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.reloadStats()
    }

    private fun importSave(game: Game, uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            val success = runCatching {
                val target = app.states.saveFile(game.id)
                contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use(input::copyTo)
                } ?: error("Could not open selected save")
            }.isSuccess
            runOnUiThread {
                Toast.makeText(this@MainActivity, getString(if (success) R.string.save_imported else R.string.save_file_missing), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun exportSave(game: Game, uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            val success = runCatching {
                val source = app.states.saveFile(game.id)
                if (!source.isFile) error("No save")
                contentResolver.openOutputStream(uri)?.use { output -> source.inputStream().use { it.copyTo(output) } }
                    ?: error("Could not open destination")
            }.isSuccess
            runOnUiThread {
                Toast.makeText(this@MainActivity, getString(if (success) R.string.save_exported else R.string.save_file_missing), Toast.LENGTH_LONG).show()
            }
        }
    }
}
