package com.khais42x.pocketlink.omni.ui

import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry
import com.khais42x.pocketlink.omni.core.LaunchRequest
import com.khais42x.pocketlink.omni.library.RomEntry
import com.khais42x.pocketlink.omni.library.ShellViewModel
import dev.neofodere.agba.R as AgbaR
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.GameIdResolver

private val OmniBlue = Color(0xFF38BDF8)

@Composable
fun OmniMultiplayerScreen(
    viewModel: ShellViewModel,
    preselectUri: String?,
    preselectCore: CoreId?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = watermelon

    var selected by remember { mutableStateOf<RomEntry?>(null) }
    var showPicker by remember { mutableStateOf(preselectUri == null) }
    var code by remember { mutableStateOf("") }
    var generatedCode by remember { mutableStateOf<String?>(null) }

    val initialSettings = remember { context.app.settings }
    var host by remember { mutableStateOf(initialSettings.linkHost) }
    var portText by remember { mutableStateOf(initialSettings.linkPort.toString()) }

    val availableGames = remember(viewModel.games) {
        viewModel.games.filter { it.core != CoreId.GC }.sortedBy { it.title.lowercase() }
    }

    LaunchedEffect(viewModel.games, preselectUri) {
        if (preselectUri != null && selected == null) {
            val matched = viewModel.games.firstOrNull { it.uri.toString() == preselectUri }
            if (matched != null) {
                selected = matched
                showPicker = false
            }
        }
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
        WatermelonSectionLabel("GAME FOR MULTIPLAYER")
        WatermelonCard {
            Column(modifier = Modifier.padding(16.dp)) {
                if (selected != null) {
                    val entry = selected!!
                    val platformLabel = when (entry.core) {
                        CoreId.DS -> "Nintendo DS"
                        CoreId.GBA -> "Game Boy Advance"
                        CoreId.GC -> "GameCube"
                    }
                    val platformTag = when (entry.core) {
                        CoreId.DS -> "DS"
                        CoreId.GBA -> "GBA"
                        CoreId.GC -> "GC"
                    }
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
                                text = entry.title,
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
                        OutlinedButton(
                            onClick = { showPicker = !showPicker },
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Text(if (showPicker) "Hide" else "Change", color = colors.text)
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No game selected",
                            color = colors.text2,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = { showPicker = true }) {
                            Text("Select Game")
                        }
                    }
                }
            }
        }

        // Game Picker List
        if (showPicker) {
            WatermelonCard {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = "Select a Game",
                        fontWeight = FontWeight.Bold,
                        color = colors.text,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                    ) {
                        items(availableGames, key = { it.uri.toString() }) { entry ->
                            val isSelected = selected?.uri == entry.uri
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) OmniBlue.copy(alpha = 0.15f) else Color.Transparent)
                                    .clickable {
                                        selected = entry
                                        generatedCode = null
                                        code = ""
                                        showPicker = false
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry.title,
                                    color = if (isSelected) OmniBlue else colors.text,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = entry.core.label,
                                    color = colors.text3,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Actions Card (when a game is selected)
        if (selected != null) {
            val entry = selected!!
            val isGba = entry.core == CoreId.GBA
            val isDs = entry.core == CoreId.DS

            WatermelonSectionLabel("ROOM ACTIONS")
            WatermelonCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Generated Room Code Banner (GBA)
                    if (isGba && generatedCode != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(OmniBlue.copy(alpha = 0.15f))
                                .border(1.dp, OmniBlue, RoundedCornerShape(10.dp))
                                .padding(12.dp),
                        ) {
                            Text(
                                text = "Your room code: $generatedCode — share it, then start the game",
                                color = colors.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    // Create Room Primary Button
                    val createButtonLabel = if (isGba && generatedCode != null) "Start game" else "Create room"
                    Button(
                        onClick = {
                            if (isDs) {
                                val core = CoreRegistry.find(CoreId.DS)
                                val intent = core?.multiplayerIntent(context)
                                intent?.putExtra("rom_uri", entry.uri.toString())
                                if (intent != null) context.startActivity(intent)
                            } else if (isGba) {
                                if (generatedCode == null) {
                                    val it = generateRoomCode()
                                    generatedCode = it
                                    code = it
                                } else {
                                    val port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: initialSettings.linkPort
                                    val agbaSettings = context.app.settings
                                    agbaSettings.linkMode = "ONLINE"
                                    agbaSettings.linkHost = host.trim()
                                    agbaSettings.linkPort = port
                                    agbaSettings.linkRoomCode = generatedCode!!
                                    launchGame(context, entry)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0284C7),
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Text(createButtonLabel, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }

                    // Join Room Section
                    WatermelonRowSeparator()

                    Text("Join Existing Room", fontWeight = FontWeight.Bold, color = colors.text, fontSize = 14.sp)
                    OutlinedTextField(
                        value = code,
                        onValueChange = { input ->
                            code = input.uppercase().filter(Char::isLetterOrDigit).take(12)
                        },
                        label = { Text("Room Code", color = colors.text2) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text,
                            focusedBorderColor = OmniBlue,
                            unfocusedBorderColor = colors.line,
                        ),
                    )

                    Button(
                        onClick = {
                            if (isGba) {
                                if (code.length != 6) {
                                    Toast.makeText(context, "GBA room codes are 6 characters", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: initialSettings.linkPort
                                val agbaSettings = context.app.settings
                                agbaSettings.linkMode = "ONLINE"
                                agbaSettings.linkHost = host.trim()
                                agbaSettings.linkPort = port
                                agbaSettings.linkRoomCode = code
                                launchGame(context, entry)
                            } else if (isDs) {
                                if (code.length < 4) {
                                    Toast.makeText(context, "Enter a valid DS join code", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val core = CoreRegistry.find(CoreId.DS)
                                val intent = core?.multiplayerIntent(context)
                                intent?.putExtra("join", code)
                                if (intent != null) context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Join room")
                    }

                    // GBA Specific Options: Host / Port & Local 2-Player
                    if (isGba) {
                        WatermelonRowSeparator()

                        Text("Relay Server Settings", fontWeight = FontWeight.Bold, color = colors.text, fontSize = 14.sp)
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("Relay Host Address", color = colors.text2) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { input ->
                                portText = input.filter(Char::isDigit).take(5)
                            },
                            label = { Text("UDP Port", color = colors.text2) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedButton(
                            onClick = {
                                val agbaSettings = context.app.settings
                                agbaSettings.linkMode = "LOCAL"
                                agbaSettings.linkLocalGameId = null
                                launchGame(context, entry)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Local 2-player (same game)", color = colors.text)
                        }

                        Text(
                            text = "Anyone with the same code on the GBA relay joins your game. DS and GBA rooms can't connect to each other.",
                            color = colors.text3,
                            fontSize = 11.sp,
                        )
                    }

                    // DS Specific Help Text
                    if (isDs) {
                        Text(
                            text = "Nearby + online DS rooms are managed in the DS lobby. If your game is missing there, add its folder in DS Settings → ROMs.",
                            color = colors.text3,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun generateRoomCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return (1..6).map { chars.random() }.joinToString("")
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
