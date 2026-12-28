package com.khais42x.pocketlink.omni.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry
import com.khais42x.pocketlink.omni.library.ShellViewModel

@Composable
fun SettingsHubScreen(
    viewModel: ShellViewModel,
    onAddFolder: () -> Unit,
    onSwitchToMultiplayerTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = watermelon

    val registeredCores = remember { CoreRegistry.cores.associateBy { it.id } }
    val dsCore = registeredCores[CoreId.DS]
    val gbaCore = registeredCores[CoreId.GBA]

    val dsIntent = remember(dsCore) { dsCore?.settingsIntent(context) }
    val gbaIntent = remember(gbaCore) { gbaCore?.settingsIntent(context) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Settings",
            color = colors.text,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )

        // Omni Section
        WatermelonSectionLabel("OMNI SHELL")
        WatermelonCard {
            SettingsRow(
                title = "Library Folders",
                subtitle = "${viewModel.folders.size} folder(s) configured. Tap to add folder.",
                enabled = true,
                onClick = onAddFolder,
            )
            WatermelonRowSeparator()
            SettingsRow(
                title = "Multiplayer Defaults",
                subtitle = "Configure display name and multiplayer modes",
                enabled = true,
                onClick = onSwitchToMultiplayerTab,
            )
        }

        // Nintendo DS Section
        WatermelonSectionLabel("NINTENDO DS")
        WatermelonCard {
            SettingsRow(
                title = "DS Core Settings",
                subtitle = "Save, video, input, cheats & firmware settings",
                enabled = dsIntent != null,
                onClick = { dsIntent?.let { context.startActivity(it) } },
            )
        }

        // Game Boy / GBA Section
        WatermelonSectionLabel("GAME BOY / GBA")
        WatermelonCard {
            SettingsRow(
                title = "GBA Core Settings",
                subtitle = "Video, audio, controls, multiplayer & BIOS",
                enabled = gbaIntent != null,
                onClick = { gbaIntent?.let { context.startActivity(it) } },
            )
        }

        // GameCube / Wii Section
        WatermelonSectionLabel("GAMECUBE / WII")
        WatermelonCard {
            SettingsRow(
                title = "GameCube / Wii Settings",
                subtitle = "Coming soon",
                enabled = false,
                onClick = {},
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = watermelon
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) colors.text else colors.text3,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = if (enabled) colors.text2 else colors.text3.copy(alpha = 0.6f),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
