package com.khais42x.pocketlink.omni.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.CoreRegistry
import com.khais42x.pocketlink.omni.core.MultiplayerMode
import com.khais42x.pocketlink.omni.core.MultiplayerRequest
import com.khais42x.pocketlink.omni.library.ShellViewModel

private const val PREFS_MP = "omni_mp_prefs"
private const val KEY_PROFILE_NAME = "omni_mp_profile_name"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiplayerHubScreen(
    viewModel: ShellViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = watermelon

    val prefs = remember { context.getSharedPreferences(PREFS_MP, Context.MODE_PRIVATE) }
    var profileName by rememberSaveable { mutableStateOf(prefs.getString(KEY_PROFILE_NAME, "") ?: "") }
    var selectedCoreId by rememberSaveable { mutableStateOf(CoreId.DS) }
    var selectedMode by rememberSaveable { mutableStateOf(MultiplayerMode.CREATE) }
    var selectedRomUriStr by rememberSaveable { mutableStateOf<String?>(null) }
    var joinCode by rememberSaveable { mutableStateOf("") }
    var remoteHost by rememberSaveable { mutableStateOf("127.0.0.1") }
    var remotePortStr by rememberSaveable { mutableStateOf("8000") }
    var onlineRoomCode by rememberSaveable { mutableStateOf("") }

    val registeredCores = remember { CoreRegistry.cores.associateBy { it.id } }
    val selectedCore = registeredCores[selectedCoreId]

    // Available modes per core
    val availableModes = when (selectedCoreId) {
        CoreId.DS -> listOf(MultiplayerMode.CREATE, MultiplayerMode.JOIN)
        CoreId.GBA -> listOf(MultiplayerMode.LOCAL, MultiplayerMode.REMOTE, MultiplayerMode.ONLINE)
        CoreId.GC -> emptyList()
    }

    // Ensure selected mode is supported by selected core
    if (selectedMode !in availableModes && availableModes.isNotEmpty()) {
        selectedMode = availableModes.first()
    }

    // ROM list for selected core
    val availableRoms = remember(viewModel.games, selectedCore) {
        if (selectedCore == null) emptyList()
        else viewModel.games.filter { it.core == selectedCore.id }
    }

    val selectedRom = availableRoms.find { it.uri.toString() == selectedRomUriStr } ?: availableRoms.firstOrNull()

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

        // Profile / Display Name
        WatermelonSectionLabel("PROFILE NAME")
        OutlinedTextField(
            value = profileName,
            onValueChange = {
                profileName = it
                prefs.edit().putString(KEY_PROFILE_NAME, it).apply()
            },
            label = { Text("Display Name", color = colors.text2) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.text,
                unfocusedTextColor = colors.text,
                focusedBorderColor = colors.green,
                unfocusedBorderColor = colors.line,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
            ),
        )

        // Core Selector Chips
        WatermelonSectionLabel("SELECT SYSTEM")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CoreId.entries.forEach { coreId ->
                val core = registeredCores[coreId]
                val isAvailable = core != null && (core.capabilities.localLink || core.capabilities.onlineLink)
                val isSelected = selectedCoreId == coreId

                val chipBg = when {
                    isSelected -> colors.green
                    isAvailable -> colors.surface
                    else -> colors.surface.copy(alpha = 0.5f)
                }
                val chipText = when {
                    isSelected -> Color.White
                    isAvailable -> colors.text
                    else -> colors.text3
                }
                val labelText = if (isAvailable) coreId.label else "${coreId.label} — coming soon"

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(chipBg)
                        .border(1.dp, if (isSelected) colors.green else colors.line, RoundedCornerShape(20.dp))
                        .clickable(enabled = isAvailable) {
                            selectedCoreId = coreId
                            selectedRomUriStr = null
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(text = labelText, color = chipText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // ROM Selector
        WatermelonSectionLabel("SELECT GAME")
        if (selectedCore == null) {
            WatermelonCard {
                Text(
                    text = "No core registered for ${selectedCoreId.label}.",
                    color = colors.text2,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else if (availableRoms.isEmpty()) {
            WatermelonCard {
                Text(
                    text = "No ${selectedCoreId.label} ROMs found in your library folders.",
                    color = colors.text2,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            WatermelonCard {
                Column(modifier = Modifier.padding(8.dp)) {
                    availableRoms.forEach { rom ->
                        val isSelected = selectedRom?.uri == rom.uri
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) colors.green.copy(alpha = 0.15f) else Color.Transparent)
                                .clickable { selectedRomUriStr = rom.uri.toString() }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = rom.title,
                                color = if (isSelected) colors.green else colors.text,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Mode Selector
        if (availableModes.isNotEmpty()) {
            WatermelonSectionLabel("MULTIPLAYER MODE")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                availableModes.forEach { mode ->
                    val isSelected = selectedMode == mode
                    val modeLabel = when (mode) {
                        MultiplayerMode.CREATE -> "Create Lobby"
                        MultiplayerMode.JOIN -> "Join Code"
                        MultiplayerMode.LOCAL -> "Local Link"
                        MultiplayerMode.REMOTE -> "Remote Host"
                        MultiplayerMode.ONLINE -> "Online Room"
                        else -> mode
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isSelected) colors.green else colors.surface)
                            .border(1.dp, if (isSelected) colors.green else colors.line, RoundedCornerShape(20.dp))
                            .clickable { selectedMode = mode }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = modeLabel,
                            color = if (isSelected) Color.White else colors.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            // Mode-specific parameter inputs
            when (selectedMode) {
                MultiplayerMode.JOIN -> {
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it },
                        label = { Text("Lobby Join Code", color = colors.text2) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text,
                            focusedBorderColor = colors.green,
                            unfocusedBorderColor = colors.line,
                        ),
                    )
                }
                MultiplayerMode.REMOTE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = remoteHost,
                            onValueChange = { remoteHost = it },
                            label = { Text("Host Address", color = colors.text2) },
                            singleLine = true,
                            modifier = Modifier.weight(2f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.text,
                                unfocusedTextColor = colors.text,
                                focusedBorderColor = colors.green,
                                unfocusedBorderColor = colors.line,
                            ),
                        )
                        OutlinedTextField(
                            value = remotePortStr,
                            onValueChange = { remotePortStr = it },
                            label = { Text("Port", color = colors.text2) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.text,
                                unfocusedTextColor = colors.text,
                                focusedBorderColor = colors.green,
                                unfocusedBorderColor = colors.line,
                            ),
                        )
                    }
                }
                MultiplayerMode.ONLINE -> {
                    OutlinedTextField(
                        value = onlineRoomCode,
                        onValueChange = { onlineRoomCode = it },
                        label = { Text("Online Room Code", color = colors.text2) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text,
                            focusedBorderColor = colors.green,
                            unfocusedBorderColor = colors.line,
                        ),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Start Multiplayer Button
        Button(
            onClick = {
                if (selectedCore == null) {
                    Toast.makeText(context, "Multiplayer not available for this core yet", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                val romUri = selectedRom?.uri ?: Uri.EMPTY
                val romName = selectedRom?.name ?: ""
                val request = MultiplayerRequest(
                    rom = romUri,
                    displayName = if (profileName.isNotBlank()) profileName else "Player",
                    mode = selectedMode,
                    joinCode = if (selectedMode == MultiplayerMode.JOIN) joinCode else if (selectedMode == MultiplayerMode.ONLINE) onlineRoomCode else null,
                    host = if (selectedMode == MultiplayerMode.REMOTE) remoteHost else null,
                    port = if (selectedMode == MultiplayerMode.REMOTE) remotePortStr.toIntOrNull() else null,
                )

                val intent = selectedCore.multiplayerIntent(context, request)
                if (intent != null) {
                    context.startActivity(intent)
                } else {
                    Toast.makeText(context, "Multiplayer not available for this core yet", Toast.LENGTH_SHORT).show()
                }
            },
            enabled = selectedCore != null,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.green,
                contentColor = Color.White,
            ),
            shape = RoundedCornerShape(24.dp),
        ) {
            Text("Launch Multiplayer Session", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}
