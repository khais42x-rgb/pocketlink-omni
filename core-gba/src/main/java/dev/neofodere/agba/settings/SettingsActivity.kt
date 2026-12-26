package dev.neofodere.agba.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.neofodere.agba.BaseActivity
import dev.neofodere.agba.BuildConfig
import dev.neofodere.agba.R
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.AppLanguage
import dev.neofodere.agba.data.OrientationMode
import dev.neofodere.agba.data.PadAction
import dev.neofodere.agba.data.Renderer
import dev.neofodere.agba.data.ScaleMode
import dev.neofodere.agba.data.Settings
import dev.neofodere.agba.data.ThemeMode
import dev.neofodere.agba.data.VideoFilter
import dev.neofodere.agba.ui.AgbaHeader
import dev.neofodere.agba.ui.AgbaTheme
import java.io.File

class SettingsActivity : BaseActivity() {
    private lateinit var settings: Settings
    private var directoryTarget: Platform? = null
    private var biosTarget: String? = null
    private var captureTarget by mutableStateOf<PadAction?>(null)
    private var revision by mutableIntStateOf(0)

    private val directoryPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val platform = directoryTarget
        if (uri != null && platform != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            settings.setRomDirectory(platform, uri.toString())
            revision++
        }
        directoryTarget = null
    }

    private val biosPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val key = biosTarget
        if (uri != null && key != null) importBios(key, uri)
        biosTarget = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = app.settings
        setContent {
            AgbaTheme {
                SettingsScreen(
                    settings = settings,
                    revision = revision,
                    versionName = versionName(),
                    initialPage = intent.getStringExtra(EXTRA_PAGE)?.let { runCatching { Page.valueOf(it) }.getOrNull() },
                    capturing = captureTarget,
                    onPickDirectory = {
                        directoryTarget = it
                        directoryPicker.launch(null)
                    },
                    onClearDirectory = {
                        settings.setRomDirectory(it, null)
                        revision++
                    },
                    onPickBios = {
                        biosTarget = it
                        biosPicker.launch(arrayOf("*/*"))
                    },
                    onClearBios = {
                        settings.biosPath(it)?.let { path -> File(path).delete() }
                        settings.setBiosPath(it, null)
                        revision++
                    },
                    onCapture = { captureTarget = it },
                    onLanguageChanged = ::recreate,
                    onBack = ::finish,
                )
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = captureTarget ?: return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode != KeyEvent.KEYCODE_BACK) {
            settings.setPadBinding(action, event.keyCode)
            captureTarget = null
            revision++
        }
        return event.keyCode != KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(event)
    }

    private fun importBios(key: String, uri: Uri) {
        val target = File(File(filesDir, "bios").apply { mkdirs() }, "$key.bin")
        val copied = runCatching {
            contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
        }.isSuccess
        if (copied) {
            settings.setBiosPath(key, target.path)
            revision++
        }
    }

    companion object {
        private const val EXTRA_PAGE = "dev.neofodere.agba.PAGE"

        fun intentFor(context: Context, page: Page? = null): Intent =
            Intent(context, SettingsActivity::class.java).apply { page?.let { putExtra(EXTRA_PAGE, it.name) } }
    }

    private fun versionName(): String = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
}

enum class Page(@StringRes val title: Int, @StringRes val summary: Int, @DrawableRes val icon: Int) {
    APPEARANCE(R.string.appearance, R.string.appearance_summary, R.drawable.ic_palette),
    ROM_FOLDERS(R.string.rom_folders, R.string.rom_summary, R.drawable.ic_folder),
    VIDEO(R.string.video, R.string.video_summary, R.drawable.ic_video),
    AUDIO(R.string.audio, R.string.audio_summary, R.drawable.ic_audio),
    EMULATION(R.string.emulation, R.string.emulation_summary, R.drawable.ic_chip),
    BIOS(R.string.bios, R.string.bios_summary, R.drawable.ic_chip),
    TOUCH(R.string.touch_controls, R.string.touch_summary, R.drawable.ic_touch),
    GAMEPAD(R.string.gamepad_sensors, R.string.gamepad_summary, R.drawable.ic_gamepad),
    MULTIPLAYER(R.string.multiplayer, R.string.multiplayer_summary, R.drawable.ic_link),
}

@Composable
private fun SettingsScreen(
    settings: Settings,
    revision: Int,
    versionName: String,
    initialPage: Page?,
    capturing: PadAction?,
    onPickDirectory: (Platform) -> Unit,
    onClearDirectory: (Platform) -> Unit,
    onPickBios: (String) -> Unit,
    onClearBios: (String) -> Unit,
    onCapture: (PadAction?) -> Unit,
    onLanguageChanged: () -> Unit,
    onBack: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(initialPage) }
    var showRemap by remember { mutableStateOf(false) }
    BackHandler(enabled = page != null) { page = null }

    Scaffold(
        containerColor = Color(0xFF141317),
        topBar = {
            AgbaHeader(
                title = stringResource(page?.title ?: R.string.settings),
                onBack = { if (page != null) page = null else onBack() },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF141317))
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            when (page) {
                null -> HomePage(versionName, onOpen = { page = it })
                Page.APPEARANCE -> AppearancePage(settings, onLanguageChanged)
                Page.ROM_FOLDERS -> RomFoldersPage(settings, revision, onPickDirectory, onClearDirectory)
                Page.VIDEO -> VideoPage(settings)
                Page.AUDIO -> AudioPage(settings)
                Page.EMULATION -> EmulationPage(settings)
                Page.BIOS -> BiosPage(settings, revision, onPickBios, onClearBios)
                Page.TOUCH -> TouchPage(settings)
                Page.GAMEPAD -> GamepadPage(settings, onRemap = { showRemap = true })
                Page.MULTIPLAYER -> MultiplayerSettingsPage(settings)
            }
        }
    }

    if (showRemap) {
        RemapDialog(settings, revision, capturing, onCapture, onDismiss = { showRemap = false })
    }
}

@Composable
private fun HomePage(versionName: String, onOpen: (Page) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Section 1: General Settings
        SectionTitle("General")
        SettingsCard {
            SettingRow(
                title = stringResource(R.string.appearance),
                subtitle = stringResource(R.string.appearance_summary),
                onClick = { onOpen(Page.APPEARANCE) },
            )
            SettingRow(
                title = stringResource(R.string.rom_folders),
                subtitle = stringResource(R.string.rom_summary),
                onClick = { onOpen(Page.ROM_FOLDERS) },
            )
        }

        // Section 2: Game Boy Advance Core Settings
        SectionTitle("Game Boy Advance")
        SettingsCard {
            SettingRow(
                title = stringResource(R.string.video),
                subtitle = stringResource(R.string.video_summary),
                onClick = { onOpen(Page.VIDEO) },
            )
            SettingRow(
                title = stringResource(R.string.audio),
                subtitle = stringResource(R.string.audio_summary),
                onClick = { onOpen(Page.AUDIO) },
            )
            SettingRow(
                title = stringResource(R.string.emulation),
                subtitle = stringResource(R.string.emulation_summary),
                onClick = { onOpen(Page.EMULATION) },
            )
            SettingRow(
                title = stringResource(R.string.bios),
                subtitle = stringResource(R.string.bios_summary),
                onClick = { onOpen(Page.BIOS) },
            )
            SettingRow(
                title = stringResource(R.string.touch_controls),
                subtitle = stringResource(R.string.touch_summary),
                onClick = { onOpen(Page.TOUCH) },
            )
            SettingRow(
                title = stringResource(R.string.gamepad_sensors),
                subtitle = stringResource(R.string.gamepad_summary),
                onClick = { onOpen(Page.GAMEPAD) },
            )
            SettingRow(
                title = stringResource(R.string.multiplayer),
                subtitle = stringResource(R.string.multiplayer_summary),
                onClick = { onOpen(Page.MULTIPLAYER) },
            )
        }

        // Section 3: App Version Information-Only Footer
        Spacer(Modifier.height(8.dp))
        SettingsCard {
            SettingRow(
                title = stringResource(R.string.app_version),
                subtitle = versionName,
                onClick = null,
            )
        }
    }
}

@Composable
private fun AppearancePage(settings: Settings, onLanguageChanged: () -> Unit) {
    SectionTitle("General Appearance")
    SettingsCard {
        var themeDialog by remember { mutableStateOf(false) }
        var orientDialog by remember { mutableStateOf(false) }
        var langDialog by remember { mutableStateOf(false) }

        SettingRow(
            title = stringResource(R.string.theme),
            subtitle = stringResource(settings.themeMode.label),
            onClick = { themeDialog = true },
        )
        SettingRow(
            title = stringResource(R.string.orientation),
            subtitle = stringResource(settings.orientation.label),
            onClick = { orientDialog = true },
        )
        SettingRow(
            title = stringResource(R.string.language),
            subtitle = stringResource(settings.language.label),
            onClick = { langDialog = true },
        )

        if (themeDialog) {
            OptionDialog(
                title = stringResource(R.string.theme),
                options = ThemeMode.entries.map { it to stringResource(it.label) },
                selected = settings.themeMode,
                onSelect = { settings.themeMode = it },
                onDismiss = { themeDialog = false },
            )
        }
        if (orientDialog) {
            OptionDialog(
                title = stringResource(R.string.orientation),
                options = OrientationMode.entries.map { it to stringResource(it.label) },
                selected = settings.orientation,
                onSelect = { settings.orientation = it },
                onDismiss = { orientDialog = false },
            )
        }
        if (langDialog) {
            OptionDialog(
                title = stringResource(R.string.language),
                options = AppLanguage.entries.map { it to stringResource(it.label) },
                selected = settings.language,
                onSelect = {
                    settings.language = it
                    onLanguageChanged()
                },
                onDismiss = { langDialog = false },
            )
        }
    }
}

@Composable
private fun RomFoldersPage(
    settings: Settings,
    revision: Int,
    onPickDirectory: (Platform) -> Unit,
    onClearDirectory: (Platform) -> Unit,
) {
    SectionTitle("ROM Search Directories")
    SettingsCard {
        Platform.entries.forEach { platform ->
            val path = settings.romDirectory(platform)
            SettingRow(
                title = platform.label,
                subtitle = path ?: stringResource(R.string.not_set),
                onClick = { onPickDirectory(platform) },
                trailing = {
                    if (path != null) {
                        TextButton(onClick = { onClearDirectory(platform) }) {
                            Text(stringResource(R.string.remove), color = Color(0xFFF44336))
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun VideoPage(settings: Settings) {
    SectionTitle("Video & Display")
    SettingsCard {
        var rendererDialog by remember { mutableStateOf(false) }
        var filterDialog by remember { mutableStateOf(false) }
        var portraitDialog by remember { mutableStateOf(false) }
        var landscapeDialog by remember { mutableStateOf(false) }

        SettingRow(
            title = stringResource(R.string.renderer),
            subtitle = stringResource(settings.renderer.label),
            onClick = { rendererDialog = true },
        )
        SettingRow(
            title = stringResource(R.string.scaling_portrait),
            subtitle = stringResource(settings.scalePortrait.label),
            onClick = { portraitDialog = true },
        )
        SettingRow(
            title = stringResource(R.string.scaling_landscape),
            subtitle = stringResource(settings.scaleLandscape.label),
            onClick = { landscapeDialog = true },
        )
        SettingRow(
            title = stringResource(R.string.filter),
            subtitle = stringResource(settings.filter.label),
            onClick = { filterDialog = true },
        )

        if (rendererDialog) {
            OptionDialog(
                title = stringResource(R.string.renderer),
                options = Renderer.entries.map { it to stringResource(it.label) },
                selected = settings.renderer,
                onSelect = { settings.renderer = it },
                onDismiss = { rendererDialog = false },
            )
        }
        if (filterDialog) {
            OptionDialog(
                title = stringResource(R.string.filter),
                options = VideoFilter.entries.map { it to stringResource(it.label) },
                selected = settings.filter,
                onSelect = { settings.filter = it },
                onDismiss = { filterDialog = false },
            )
        }
        if (portraitDialog) {
            OptionDialog(
                title = stringResource(R.string.scaling_portrait),
                options = ScaleMode.entries.map { it to stringResource(it.label) },
                selected = settings.scalePortrait,
                onSelect = { settings.scalePortrait = it },
                onDismiss = { portraitDialog = false },
            )
        }
        if (landscapeDialog) {
            OptionDialog(
                title = stringResource(R.string.scaling_landscape),
                options = ScaleMode.entries.map { it to stringResource(it.label) },
                selected = settings.scaleLandscape,
                onSelect = { settings.scaleLandscape = it },
                onDismiss = { landscapeDialog = false },
            )
        }
    }
}

@Composable
private fun AudioPage(settings: Settings) {
    SectionTitle("Audio Output")
    SettingsCard {
        SwitchRow(
            title = stringResource(R.string.mute),
            get = { settings.mute },
            set = { settings.mute = it },
        )
        SliderRow(
            title = stringResource(R.string.volume),
            get = { settings.volume },
            set = { settings.volume = it },
            valueRange = 0f..100f,
            format = { "$it%" },
        )
    }
}

@Composable
private fun EmulationPage(settings: Settings) {
    SectionTitle("Emulation Speed")
    SettingsCard {
        SliderRow(
            title = stringResource(R.string.ff_speed),
            get = { settings.fastForwardSpeed },
            set = { settings.fastForwardSpeed = it },
            valueRange = 0f..8f,
            format = { if (it == 0) "Uncapped" else "${it}x" },
        )
        SliderRow(
            title = stringResource(R.string.frameskip),
            get = { settings.frameskip },
            set = { settings.frameskip = it },
            valueRange = 0f..5f,
            format = { if (it == 0) "Disabled" else "$it frames" },
        )
    }
}

@Composable
private fun BiosPage(
    settings: Settings,
    revision: Int,
    onPickBios: (String) -> Unit,
    onClearBios: (String) -> Unit,
) {
    SectionTitle("BIOS Settings")
    SettingsCard {
        SwitchRow(
            title = stringResource(R.string.use_bios),
            subtitle = stringResource(R.string.use_bios),
            get = { settings.useBios },
            set = { settings.useBios = it },
        )
        SwitchRow(
            title = stringResource(R.string.skip_bios),
            get = { settings.skipBios },
            set = { settings.skipBios = it },
        )
    }
}

@Composable
private fun TouchPage(settings: Settings) {
    SectionTitle("Touch Controls")
    SettingsCard {
        SwitchRow(
            title = stringResource(R.string.show_touch),
            get = { settings.touchControls },
            set = { settings.touchControls = it },
        )
        SliderRow(
            title = stringResource(R.string.opacity),
            get = { settings.controlsOpacity },
            set = { settings.controlsOpacity = it },
            valueRange = 0f..100f,
            format = { "$it%" },
        )
        SwitchRow(
            title = stringResource(R.string.haptic),
            get = { settings.hapticFeedback },
            set = { settings.hapticFeedback = it },
        )
    }
}

@Composable
private fun GamepadPage(settings: Settings, onRemap: () -> Unit) {
    SectionTitle("Gamepad & Controller")
    SettingsCard {
        SettingRow(
            title = "Remap Controller Buttons",
            subtitle = "Configure physical gamepad button bindings",
            onClick = onRemap,
        )
    }
}

@Composable
private fun MultiplayerSettingsPage(settings: Settings) {
    SectionTitle("Multiplayer / RFU Link")
    SettingsCard {
        var modeDialog by remember { mutableStateOf(false) }

        SettingRow(
            title = "Link Mode",
            subtitle = settings.linkMode,
            onClick = { modeDialog = true },
        )

        if (modeDialog) {
            OptionDialog(
                title = "Link Mode",
                options = listOf("OFF", "LOCAL", "REMOTE", "ONLINE").map { it to it },
                selected = settings.linkMode,
                onSelect = { settings.linkMode = it },
                onDismiss = { modeDialog = false },
            )
        }
    }
}

@Composable
private fun RemapDialog(
    settings: Settings,
    revision: Int,
    capturing: PadAction?,
    onCapture: (PadAction?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1D24),
        title = { Text("Gamepad Bindings", color = Color(0xFFF6F5F3), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PadAction.entries.forEach { action ->
                    val boundCode = settings.padBinding(action)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF2A2833))
                            .clickable { onCapture(action) }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(action.name, color = Color(0xFFF6F5F3), fontWeight = FontWeight.Bold)
                        Text(
                            if (capturing == action) "Press Button..." else "Key $boundCode",
                            color = if (capturing == action) Color(0xFF38BDF8) else Color(0xFFB3B1BD),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = Color(0xFFB3B1BD)) }
        },
    )
}
