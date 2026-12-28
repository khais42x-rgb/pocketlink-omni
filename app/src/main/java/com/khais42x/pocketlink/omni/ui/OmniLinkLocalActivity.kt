package com.khais42x.pocketlink.omni.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.library.ShellViewModel
import dev.neofodere.agba.R as AgbaR

class OmniLinkLocalActivity : ComponentActivity() {
    private val viewModel: ShellViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val romUri = intent.getStringExtra(EXTRA_ROM_URI)
        val coreStr = intent.getStringExtra(EXTRA_CORE)
        val core = coreStr?.let { runCatching { CoreId.valueOf(it) }.getOrNull() }
        val title = intent.getStringExtra(EXTRA_TITLE)

        setContent {
            OmniTheme {
                val colors = watermelon
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Link Local", color = colors.text) },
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
                    OmniLinkLocalScreen(
                        viewModel = viewModel,
                        romUri = romUri,
                        core = core,
                        title = title,
                        modifier = Modifier
                            .padding(padding)
                            .consumeWindowInsets(padding),
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_ROM_URI = "rom_uri"
        const val EXTRA_CORE = "core"
        const val EXTRA_TITLE = "title"

        fun intentFor(context: Context, romUri: Uri, core: CoreId, title: String): Intent {
            val intent = Intent(context, OmniLinkLocalActivity::class.java)
            intent.putExtra(EXTRA_ROM_URI, romUri.toString())
            intent.putExtra(EXTRA_CORE, core.name)
            intent.putExtra(EXTRA_TITLE, title)
            return intent
        }
    }
}
