package com.khais42x.pocketlink.omni.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khais42x.pocketlink.omni.R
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
fun OmniMultiplayerScreen(
    viewModel: ShellViewModel,
    preselectUri: String?,
    preselectCore: CoreId?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = watermelon
    val prefs = remember { context.getSharedPreferences("omni_multiplayer", Context.MODE_PRIVATE) }
    val effectiveUri = preselectUri ?: prefs.getString("last_rom_uri", null)
    var selected by remember { mutableStateOf<RomEntry?>(null) }
    var code by remember { mutableStateOf("") }
    var generatedCode by remember { mutableStateOf<String?>(null) }
    var showJoin by remember { mutableStateOf(false) }
    var showOnline by remember { mutableStateOf(false) }
    var showPickerSheet by remember { mutableStateOf(false) }

    val initialSettings = remember { context.app.settings }
    var host by remember { mutableStateOf(initialSettings.linkHost) }
    var portText by remember { mutableStateOf(initialSettings.linkPort.toString()) }

    val availableGames = remember(viewModel.games) {
        viewModel.games.filter { it.core == CoreId.GBA || it.core == CoreId.DS }.sortedBy { it.title.lowercase() }
    }

    val nearbyRooms by me.magnum.melonds.core.DsOmniBridge.nearbyRooms.collectAsState()

    val isGba = selected?.core == CoreId.GBA
    val isDs = selected?.core == CoreId.DS

    var gbaRooms by remember { mutableStateOf<List<GbaRoom>>(emptyList()) }
    LaunchedEffect(isGba, host, portText) {
        if (isGba) {
            val port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: initialSettings.linkPort
            while (true) {
                gbaRooms = GbaRelayPollClient.fetchRooms(host.trim(), port)
                kotlinx.coroutines.delay(5000L)
            }
        } else {
            gbaRooms = emptyList()
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> me.magnum.melonds.core.DsOmniBridge.acquireNearby(context)
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> kotlinx.coroutines.runBlocking { me.magnum.melonds.core.DsOmniBridge.pauseNearby() }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        me.magnum.melonds.core.DsOmniBridge.acquireNearby(context)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            me.magnum.melonds.core.DsOmniBridge.releaseNearby()
        }
    }

    LaunchedEffect(viewModel.games, effectiveUri) {
        if (selected == null && viewModel.games.isNotEmpty()) {
            val matched = effectiveUri?.let { uri ->
                viewModel.games.firstOrNull { it.uri.toString() == uri }
            }
            selected = matched ?: availableGames.firstOrNull()
        }
    }

    LaunchedEffect(selected) {
        selected?.let {
            prefs.edit().putString("last_rom_uri", it.uri.toString()).apply()
        }
    }

    if (showPickerSheet) {
        GamePickerOverlay(
            roms = availableGames,
            onSelect = { rom ->
                selected = rom
                generatedCode = null
                code = ""
                showPickerSheet = false
            },
            onDismiss = { showPickerSheet = false },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MultiplayerHeader(
            title = multiplayerTitle(),
            subtitle = null,
            onProfile = {
                Toast.makeText(context, "Player Profile", Toast.LENGTH_SHORT).show()
            },
        )

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuTile(
                    onClick = {
                        val entry = selected
                        if (entry == null) {
                            Toast.makeText(context, "Long-press a game, then choose Link Local", Toast.LENGTH_SHORT).show()
                            return@MenuTile
                        }
                        showJoin = false
                        showOnline = false
                        if (entry.core == CoreId.DS) {
                            val dsCore = CoreRegistry.find(CoreId.DS)
                            val intent = dsCore?.multiplayerIntent(context)
                            intent?.putExtra("rom_uri", entry.uri.toString())
                            if (intent != null) context.startActivity(intent)
                        } else if (entry.core == CoreId.GBA) {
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
                    modifier = Modifier.weight(1f),
                    leading = {
                        Icon(
                            painter = painterResource(R.drawable.ic_mp_add),
                            contentDescription = null,
                            tint = colors.text,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                ) {
                    TileTitle("Create room")
                }

                MenuTile(
                    onClick = {
                        showJoin = !showJoin
                        showOnline = false
                    },
                    modifier = Modifier.weight(1f),
                    leading = {
                        Icon(
                            painter = painterResource(R.drawable.ic_mp_keyboard),
                            contentDescription = null,
                            tint = colors.text,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                ) {
                    TileTitle("Enter code")
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuTile(
                    onClick = {
                        showOnline = !showOnline
                        showJoin = false
                    },
                    modifier = Modifier.weight(1f),
                    leading = {
                        Icon(
                            painter = painterResource(R.drawable.ic_mp_cloud),
                            contentDescription = null,
                            tint = Color(0xFFD4A017),
                            modifier = Modifier.size(20.dp),
                        )
                    },
                ) {
                    TileTitle("Online Room")
                }

                MenuTile(
                    onClick = { showPickerSheet = true },
                    modifier = Modifier.weight(1f),
                    leading = {
                        Icon(
                            painter = painterResource(dev.neofodere.agba.R.drawable.ic_gamepad),
                            contentDescription = null,
                            tint = colors.text,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                ) {
                    Text(
                        text = "SELECTED GAME",
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = colors.text2,
                        maxLines = 1,
                    )
                    Text(
                        text = selected?.title ?: "No Game Selected — Tap to Choose",
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (selected != null) {
            val entry = selected!!
            val isGba = entry.core == CoreId.GBA
            val isDs = entry.core == CoreId.DS

            if (isGba && generatedCode != null) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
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
                    Button(
                        onClick = {
                            val port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: initialSettings.linkPort
                            val agbaSettings = context.app.settings
                            agbaSettings.linkMode = "ONLINE"
                            agbaSettings.linkHost = host.trim()
                            agbaSettings.linkPort = port
                            agbaSettings.linkRoomCode = generatedCode!!
                            launchGame(context, entry)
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
                        Text("Start game", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }

            if (showJoin) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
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
                                val dsCore = CoreRegistry.find(CoreId.DS)
                                val intent = dsCore?.multiplayerIntent(context)
                                intent?.putExtra("join", code)
                                if (intent != null) context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Join room")
                    }
                }
            }

            if (showOnline) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (isGba) {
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
                    } else if (isDs) {
                        Button(
                            onClick = {
                                val dsCore = CoreRegistry.find(CoreId.DS)
                                val intent = dsCore?.multiplayerIntent(context)
                                intent?.putExtra("rom_uri", entry.uri.toString())
                                if (intent != null) context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = OmniBlue),
                        ) {
                            Text("Open DS lobby", color = Color.White)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            val displayRoomsCount = if (isGba) gbaRooms.size else nearbyRooms.size
            val isRoomsEmpty = if (isGba) gbaRooms.isEmpty() else nearbyRooms.isEmpty()

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(me.magnum.melonds.R.string.mp_nearby), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                        Pulse()
                        Mono(stringResource(me.magnum.melonds.R.string.mp_searching).uppercase(), size = 10.5.sp, spacing = 1.5.sp)
                    }
                    val countStr = pluralStringResource(me.magnum.melonds.R.plurals.mp_rooms, displayRoomsCount, displayRoomsCount)
                    Mono(countStr, size = 11.sp, color = colors.text2)
                }

                Spacer(Modifier.height(6.dp))

                if (isRoomsEmpty) {
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            stringResource(me.magnum.melonds.R.string.mp_nearby_empty),
                            color = colors.text2,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            modifier = Modifier.widthIn(max = 520.dp),
                        )
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (isGba) {
                            items(gbaRooms, key = { it.code }) { room ->
                                RoomCard(
                                    room = null,
                                    titleText = room.code,
                                    metaText = "${room.players}/2 · GBA",
                                    onClick = {
                                        val port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: initialSettings.linkPort
                                        val agbaSettings = context.app.settings
                                        agbaSettings.linkMode = "ONLINE"
                                        agbaSettings.linkHost = host.trim()
                                        agbaSettings.linkPort = port
                                        agbaSettings.linkRoomCode = room.code
                                        launchGame(context, selected!!)
                                    },
                                    onFocused = {},
                                )
                            }
                        } else {
                            items(nearbyRooms, key = { it.key }) { room ->
                                RoomCard(
                                    room = room,
                                    onClick = {
                                        val dsCore = CoreRegistry.find(CoreId.DS)
                                        val intent = dsCore?.multiplayerIntent(context)
                                        intent?.putExtra("join", room.key)
                                        if (intent != null) context.startActivity(intent)
                                    },
                                    onFocused = {},
                                )
                            }
                        }
                    }
                }
            }
        }

        MultiplayerFooter(
            "A" to "Join",
            "X" to "Create",
            "Y" to "Code",
            "SELECT" to "Profile",
            "B" to "Library",
        )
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
