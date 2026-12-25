package com.khais42x.pocketlink.omni

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.khais42x.pocketlink.omni.core.CoreRegistry
import com.khais42x.pocketlink.omni.core.LaunchRequest
import com.khais42x.pocketlink.omni.library.LibraryScreen
import com.khais42x.pocketlink.omni.library.RomEntry
import com.khais42x.pocketlink.omni.library.ShellViewModel
import com.khais42x.pocketlink.omni.ui.OmniTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ShellViewModel by viewModels()

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            persistAccess(uri)
            viewModel.addFolder(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            OmniTheme {
                LibraryScreen(
                    viewModel = viewModel,
                    onAddFolder = { folderPicker.launch(null) },
                    onLaunch = ::launch,
                    onOpenGbaHub = {
                        startActivity(Intent(this, dev.neofodere.agba.library.MainActivity::class.java))
                    },
                )
            }
        }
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
        startActivity(core.launchIntent(this, request))
    }

    /** Keeps access to the folder after restarts; saves next to the game need write access too. */
    private fun persistAccess(uri: Uri) {
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { contentResolver.takePersistableUriPermission(uri, readWrite) }
            .recoverCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
}
