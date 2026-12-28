package com.khais42x.pocketlink.omni.ui

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry
import com.khais42x.pocketlink.omni.library.ShellViewModel
import dev.neofodere.agba.R as AgbaR
import dev.neofodere.agba.ui.AccentGreen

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
    ) {
        WatermelonCard {
            MultiplayerHubRow(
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
            WatermelonRowSeparator()
            MultiplayerHubRow(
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
            WatermelonRowSeparator()
            MultiplayerHubRow(
                title = "GameCube / Wii: coming soon",
                subtitle = "Dolphin netplay integration",
                icon = AgbaR.drawable.ic_link,
                enabled = false,
                onClick = {},
            )
        }
    }
}

@Composable
private fun MultiplayerHubRow(
    title: String,
    subtitle: String,
    @DrawableRes icon: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = watermelon
    val tileBg = if (enabled) AccentGreen.copy(alpha = 0.15f) else colors.surface3.copy(alpha = 0.5f)
    val tileIconColor = if (enabled) AccentGreen else colors.text3

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tileBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = tileIconColor,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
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
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (enabled) {
            Icon(
                painter = painterResource(AgbaR.drawable.ic_chevron),
                contentDescription = null,
                tint = colors.text3,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
