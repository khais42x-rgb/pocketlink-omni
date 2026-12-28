package com.khais42x.pocketlink.omni.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
fun SettingsHubScreen(
    viewModel: ShellViewModel,
    onAddFolder: () -> Unit,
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
        SettingsCategoryCard(
            title = "Library Folders",
            subtitle = "${viewModel.folders.size} folder(s) configured. Tap to add folder.",
            icon = AgbaR.drawable.ic_folder,
            enabled = true,
            onClick = onAddFolder,
        )

        // Nintendo DS Section
        WatermelonSectionLabel("NINTENDO DS")
        SettingsCategoryCard(
            title = "DS Core Settings",
            subtitle = "Save, video, input, cheats & firmware settings",
            icon = AgbaR.drawable.ic_chip,
            enabled = dsIntent != null,
            onClick = { dsIntent?.let { context.startActivity(it) } },
        )

        // Game Boy / GBA Section
        WatermelonSectionLabel("GAME BOY / GBA")
        SettingsCategoryCard(
            title = "GBA Core Settings",
            subtitle = "Video, audio, controls, multiplayer & BIOS",
            icon = AgbaR.drawable.ic_chip,
            enabled = gbaIntent != null,
            onClick = { gbaIntent?.let { context.startActivity(it) } },
        )

        // GameCube / Wii Section
        WatermelonSectionLabel("GAMECUBE / WII")
        SettingsCategoryCard(
            title = "GameCube / Wii Settings",
            subtitle = "Coming soon",
            icon = AgbaR.drawable.ic_chip,
            enabled = false,
            onClick = {},
        )

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun SettingsCategoryCard(
    title: String,
    subtitle: String,
    @DrawableRes icon: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    val tileBg = if (enabled) AccentGreen.copy(alpha = 0.15f) else colors.surface3.copy(alpha = 0.5f)
    val tileIconColor = if (enabled) AccentGreen else colors.text3

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(colors.surface)
            .border(1.dp, colors.line, RoundedCornerShape(15.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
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
}
