package com.khais42x.pocketlink.omni.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry
import com.khais42x.pocketlink.omni.core.LaunchRequest
import com.khais42x.pocketlink.omni.library.RomEntry
import com.khais42x.pocketlink.omni.library.ShellViewModel
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.GameIdResolver

private val OmniBlue = Color(0xFF38BDF8)

@Composable
fun OmniLinkLocalScreen(
    viewModel: ShellViewModel,
    romUri: String?,
    core: CoreId?,
    title: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = watermelon

    val entry = remember(viewModel.games, romUri) {
        viewModel.games.firstOrNull { it.uri.toString() == romUri }
    }

    val prefs = remember { context.getSharedPreferences("omni_multiplayer", Context.MODE_PRIVATE) }
    LaunchedEffect(romUri) {
        romUri?.let { prefs.edit().putString("last_rom_uri", it).apply() }
    }

    val displayTitle = entry?.title ?: title ?: "Unknown Game"

    var selectedP2 by remember { mutableStateOf<RomEntry?>(null) }

    val platformLabel = when (core) {
        CoreId.DS -> "Nintendo DS"
        CoreId.GBA -> "Game Boy Advance"
        CoreId.GC -> "GameCube"
        else -> ""
    }
    val platformTag = when (core) {
        CoreId.DS -> "DS"
        CoreId.GBA -> "GBA"
        CoreId.GC -> "GC"
        else -> ""
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Selected Game Section
        WatermelonSectionLabel("GAME")
        WatermelonCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.surface2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = platformTag,
                            color = OmniBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = platformLabel,
                            fontSize = 12.sp,
                            color = colors.text2,
                        )
                    }
                }
            }
        }

        if (core == CoreId.GBA && entry != null) {
            val otherGbaGames = remember(viewModel.games, romUri) {
                viewModel.games.filter { it.core == CoreId.GBA && it.uri.toString() != romUri }.sortedBy { it.title.lowercase() }
            }

            WatermelonSectionLabel("PLAYER 2 ROM")
            WatermelonCard {
                Column(modifier = Modifier.padding(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selectedP2 == null) colors.surface2 else Color.Transparent)
                            .clickable { selectedP2 = null }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedP2 == null,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = OmniBlue),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("Same as Player 1 (this game)", color = colors.text)
                    }

                    otherGbaGames.forEach { otherEntry ->
                        val isSelected = selectedP2?.uri == otherEntry.uri
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) colors.surface2 else Color.Transparent)
                                .clickable { selectedP2 = otherEntry }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = OmniBlue),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = otherEntry.title,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val agbaSettings = context.app.settings
                    agbaSettings.linkMode = "LOCAL"
                    agbaSettings.linkLocalGameId = selectedP2?.let {
                        GameIdResolver.resolve(it.name, it.innerExtension).gameId
                    }
                    launchGame(context, entry)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OmniBlue,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(24.dp),
            ) {
                Text("Start Local Link", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Text(
                text = "Starts this game with a second player instance on this device.",
                color = colors.text3,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        if (core == CoreId.DS && romUri != null) {
            Text(
                text = "Local wireless on the same Wi-Fi network.",
                color = colors.text2,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            WatermelonSectionLabel("ROOM ACTIONS")
            WatermelonCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Button(
                        onClick = {
                            val dsCore = CoreRegistry.find(CoreId.DS)
                            val intent = dsCore?.multiplayerIntent(context)
                            intent?.putExtra("rom_uri", romUri)
                            intent?.putExtra("local_create", true)
                            if (intent != null) context.startActivity(intent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OmniBlue,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Text("Host local room", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            val dsCore = CoreRegistry.find(CoreId.DS)
                            val intent = dsCore?.multiplayerIntent(context)
                            intent?.putExtra("rom_uri", romUri)
                            if (intent != null) context.startActivity(intent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Text("Find nearby rooms", color = colors.text)
                    }

                    Text(
                        text = "Friends join from Link Local on their device — host above, or browse nearby rooms and tap theirs.",
                        color = colors.text3,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

private fun launchGame(context: Context, entry: RomEntry) {
    if (entry.core == CoreId.GBA) {
        val resolved = GameIdResolver.resolve(entry.name, entry.innerExtension)
        val existing = context.app.library.find(resolved.gameId)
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
        context.app.library.upsert(game)
        context.app.library.recordPlayed(game.id)
    }

    val request = LaunchRequest(
        rom = entry.uri,
        displayName = entry.name,
        innerExtension = entry.innerExtension,
        patch = entry.patch,
        patchName = entry.patchName,
    )

    val core = CoreRegistry.find(entry.core)
    val intent = core?.launchIntent(context, request)
    if (intent != null) {
        context.startActivity(intent)
    }
}
