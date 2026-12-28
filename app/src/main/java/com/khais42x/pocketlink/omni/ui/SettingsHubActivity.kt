package com.khais42x.pocketlink.omni.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.khais42x.pocketlink.omni.library.ShellViewModel
import dev.neofodere.agba.R as AgbaR

class SettingsHubActivity : ComponentActivity() {
    private val viewModel: ShellViewModel by viewModels()

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            persistAccess(uri)
            viewModel.addFolder(uri)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            OmniTheme {
                val colors = watermelon
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Settings", color = colors.text) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(
                                        painter = painterResource(AgbaR.drawable.ic_back),
                                        contentDescription = "Back",
                                        tint = colors.text,
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = colors.bg,
                                titleContentColor = colors.text,
                            ),
                        )
                    },
                    containerColor = colors.bg,
                ) { padding ->
                    SettingsHubScreen(
                        viewModel = viewModel,
                        onAddFolder = { folderPicker.launch(null) },
                        modifier = Modifier
                            .padding(padding)
                            .consumeWindowInsets(padding),
                    )
                }
            }
        }
    }

    private fun persistAccess(uri: android.net.Uri) {
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { contentResolver.takePersistableUriPermission(uri, readWrite) }
            .recoverCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    companion object {
        fun intentFor(context: Context): Intent = Intent(context, SettingsHubActivity::class.java)
    }
}
