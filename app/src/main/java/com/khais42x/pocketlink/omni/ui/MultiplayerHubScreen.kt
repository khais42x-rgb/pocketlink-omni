package com.khais42x.pocketlink.omni.ui

import android.widget.Toast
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
        WatermelonCard {
            MultiplayerRow(
                title = "Open DS multiplayer",
                subtitle = "Local wireless & online lobby management",
                enabled = dsIntent != null,
                onClick = {
                    if (dsIntent != null) {
                        context.startActivity(dsIntent)
                    } else {
                        Toast.makeText(context, "Multiplayer not available for this core yet", Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }

        // Game Boy / GBA Section
        WatermelonSectionLabel("GAME BOY / GBA")
        WatermelonCard {
            MultiplayerRow(
                title = "Open GBA multiplayer settings",
                subtitle = "RFU / Union Room link & network settings",
                enabled = gbaIntent != null,
                onClick = {
                    if (gbaIntent != null) {
                        context.startActivity(gbaIntent)
                    } else {
                        Toast.makeText(context, "Multiplayer not available for this core yet", Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }

        // GameCube / Wii Section
        WatermelonSectionLabel("GAMECUBE / WII")
        WatermelonCard {
            MultiplayerRow(
                title = "GameCube / Wii: coming soon",
                subtitle = "Dolphin netplay integration",
                enabled = false,
                onClick = {},
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MultiplayerRow(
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
