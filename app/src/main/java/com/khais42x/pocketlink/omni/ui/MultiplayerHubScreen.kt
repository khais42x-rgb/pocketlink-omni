package com.khais42x.pocketlink.omni.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry
import com.khais42x.pocketlink.omni.library.ShellViewModel
import dev.neofodere.agba.R as AgbaR

@Composable
fun MultiplayerHubScreen(
    viewModel: ShellViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = watermelon

    val registeredCores = remember { CoreRegistry.cores.associateBy { it.id } }
    val dsCore = registeredCores[CoreId.DS]
    val gbaCore = registeredCores[CoreId.GBA]

    val dsIntent = remember(dsCore) { dsCore?.multiplayerIntent(context) }
    val gbaIntent = remember(gbaCore) { gbaCore?.multiplayerIntent(context) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Multiplayer Hub",
            color = colors.text,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )

        // Nintendo DS Section
        WatermelonSectionLabel("NINTENDO DS")
        SettingsCategoryCard(
            title = "Open DS multiplayer",
            subtitle = "Local wireless & online lobby management",
            icon = AgbaR.drawable.ic_link,
            enabled = dsIntent != null,
            onClick = {
                if (dsIntent != null) {
                    context.startActivity(dsIntent)
                } else {
                    Toast.makeText(context, "Multiplayer not available for this core yet", Toast.LENGTH_SHORT).show()
                }
            },
        )

        // Game Boy / GBA Section
        WatermelonSectionLabel("GAME BOY / GBA")
        SettingsCategoryCard(
            title = "Open GBA multiplayer settings",
            subtitle = "RFU / Union Room link & network settings",
            icon = AgbaR.drawable.ic_link,
            enabled = gbaIntent != null,
            onClick = {
                if (gbaIntent != null) {
                    context.startActivity(gbaIntent)
                } else {
                    Toast.makeText(context, "Multiplayer not available for this core yet", Toast.LENGTH_SHORT).show()
                }
            },
        )

        // GameCube / Wii Section
        WatermelonSectionLabel("GAMECUBE / WII")
        SettingsCategoryCard(
            title = "GameCube / Wii: coming soon",
            subtitle = "Dolphin netplay integration",
            icon = AgbaR.drawable.ic_link,
            enabled = false,
            onClick = {},
        )

        Spacer(Modifier.height(16.dp))
    }
}
