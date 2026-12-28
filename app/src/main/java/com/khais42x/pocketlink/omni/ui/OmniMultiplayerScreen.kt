package com.khais42x.pocketlink.omni.ui

import android.content.Context
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // DS-style Header Row (In-content, no TopAppBar)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.omni_ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = buildAnnotatedString {
                        append("Multi")
                        withStyle(SpanStyle(color = colors.green)) {
                            append("player")
                        }
                    },
                    fontFamily = SpaceGrotesk,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.text,
                )
            }

            // Player Pill right
            Row(
                modifier = Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(colors.surface2)
                    .padding(end = 16.dp, start = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(OmniBlue),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(dev.neofodere.agba.R.drawable.ic_star_filled),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Player",
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = colors.text,
                )
            }
        }

        // Four 52dp tiles 2x2, DS MenuTile look
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MultiplayerMenuTile(
                    title = "Create room",
                    icon = R.drawable.ic_mp_add,
                    iconTint = colors.text,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val entry = selected
                        if (entry == null) {
                            Toast.makeText(context, "Long-press a game, then choose Link Local", Toast.LENGTH_SHORT).show()
                            return@MultiplayerMenuTile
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
                )
                MultiplayerMenuTile(
                    title = "Enter code",
                    icon = R.drawable.ic_mp_keyboard,
                    iconTint = colors.text,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        showJoin = !showJoin
                        showOnline = false
                    },
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MultiplayerMenuTile(
                    title = "Online Room",
                    icon = R.drawable.ic_mp_cloud,
                    iconTint = Color(0xFFD4A017),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        showOnline = !showOnline
                        showJoin = false
                    },
                )
                SelectedGameMenuTile(
                    gameTitle = selected?.title,
                    modifier = Modifier.weight(1f),
                    onClick = { showPickerSheet = true },
                )
            }
        }

        // Action Content Sections
        if (selected != null) {
            val entry = selected!!
            val isGba = entry.core == CoreId.GBA
            val isDs = entry.core == CoreId.DS

            // Generated Code Banner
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

            // Enter Code Section
            if (showJoin) {
                WatermelonCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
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
            }

            // Online / Settings Section
            if (showOnline) {
                WatermelonCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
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
                            Text(
                                text = "Anyone with the same code on the GBA relay joins your game. DS and GBA rooms can't connect to each other.",
                                color = colors.text3,
                                fontSize = 11.sp,
                            )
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

            Spacer(Modifier.height(8.dp))
            // Nearby rooms header like DS
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Nearby rooms",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.text,
                    )
                    // Searching indicator (dot + SEARCHING-style muted mono)
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.green),
                    )
                    Text(
                        text = "SEARCHING",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = colors.text3,
                    )
                }
                Text(
                    text = "0 rooms",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = colors.text3,
                )
            }

            if (isDs) {
                Text(
                    text = "DS rooms are discovered in the DS lobby.",
                    color = colors.text2,
                    fontSize = 14.sp,
                )
            } else if (isGba) {
                Text(
                    text = "GBA rooms are code-only — no discovery.",
                    color = colors.text2,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

@Composable
private fun MultiplayerMenuTile(
    title: String,
    @DrawableRes icon: Int,
    iconTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = watermelon
    Row(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface2)
            .border(1.dp, Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(start = 11.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.Transparent),
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SelectedGameMenuTile(
    gameTitle: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = watermelon
    Row(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface2)
            .border(1.dp, Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(start = 11.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.Transparent),
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            painter = painterResource(dev.neofodere.agba.R.drawable.ic_gamepad),
            contentDescription = null,
            tint = colors.text,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "SELECTED GAME",
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = colors.text3,
                maxLines = 1,
            )
            Text(
                text = gameTitle ?: "No Game Selected — Tap to Choose",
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

@Composable
internal fun GamePickerOverlay(
    roms: List<RomEntry>,
    onSelect: (RomEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .heightIn(max = 480.dp)
                .fillMaxWidth()
                .padding(24.dp)
                .border(1.dp, colors.line, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Select your game for this room",
                    color = colors.text,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(roms, key = { it.uri.toString() }) { item ->
                        Surface(
                            onClick = { onSelect(item) },
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surface2,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(8.dp),
                            ) {
                                Text(
                                    text = item.title,
                                    color = colors.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Cancel")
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
