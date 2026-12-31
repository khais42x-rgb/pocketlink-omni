package me.magnum.melonds.multiplayer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow
import me.magnum.melonds.domain.model.ConsoleType
import me.magnum.melonds.domain.model.DSiProfile
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.model.rom.config.RomConfig
import android.net.Uri
import me.magnum.melonds.ui.common.ExternalInfoDisplayController
import me.magnum.melonds.ui.common.rom.EmulatorLaunchValidatorDelegate
import me.magnum.melonds.ui.emulator.EmulatorActivity
import me.magnum.melonds.ui.settings.SettingsActivity
import me.magnum.melonds.ui.theme.MelonTheme

data class GbaGameRef(val title: String, val uri: String, val fileName: String,
                      val innerExtension: String?, val patchUri: String?, val coverPath: String? = null)

@AndroidEntryPoint
class MultiplayerActivity : AppCompatActivity() {
    private lateinit var validator: EmulatorLaunchValidatorDelegate
    private val viewModel: MultiplayerViewModel by viewModels()
    private val externalInfo by lazy { ExternalInfoDisplayController(this) }
    private val pad = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    private var permissionResult: (() -> Unit)? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionResult?.invoke()
        permissionResult = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        validator = EmulatorLaunchValidatorDelegate(this, object : EmulatorLaunchValidatorDelegate.Callback {
            override fun onRomValidated(rom: Rom) {
                startActivity(EmulatorActivity.getRomEmulatorActivityIntent(this@MultiplayerActivity, rom))
            }
            override fun onValidationAborted() {}
            override fun onFirmwareValidated(consoleType: ConsoleType, dsiProfile: DSiProfile?) {
                startActivity(EmulatorActivity.getFirmwareEmulatorActivityIntent(this@MultiplayerActivity, consoleType, startMultiplayerSession = true))
            }
        })
        val preferences = getSharedPreferences("pocketlink_multiplayer", Context.MODE_PRIVATE)
        val actions = MultiplayerActions(
            exit = { finish() },
            launchRom = { validator.validateRom(it) },
            launchFirmware = { validator.validateFirmware(ConsoleType.DS) },
            openBiosSettings = {
                startActivity(Intent(this, SettingsActivity::class.java)
                    .putExtra(SettingsActivity.KEY_ENTRY_POINT, SettingsActivity.CUSTOM_FIRMWARE_ENTRY_POINT))
            },
            openWifiSettings = { runCatching { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } },
            requestPermission = { done ->
                if (viewModel.directPermitted()) done() else {
                    permissionResult = done
                    val permission = MultiplayerDirectNetwork.permission()
                    permissionLauncher.launch(if (Build.VERSION.SDK_INT < 33)
                        arrayOf(permission, Manifest.permission.ACCESS_COARSE_LOCATION) else arrayOf(permission))
                }
            },
            permissionPrompted = { preferences.getBoolean("permission_prompted", false) },
            markPermissionPrompted = { preferences.edit().putBoolean("permission_prompted", true).apply() },
        )
        val initialRomUri = intent.getStringExtra(EXTRA_ROM_URI)
        val localCreate = intent.getBooleanExtra(EXTRA_LOCAL_CREATE, false)
        val preselectGba = if (intent.getStringExtra(EXTRA_CORE) == "GBA") {
            intent.getStringExtra(EXTRA_ROM_TITLE)?.let { title ->
                GbaGameRef(title, intent.getStringExtra(EXTRA_ROM_URI).orEmpty(),
                    intent.getStringExtra(EXTRA_ROM_NAME) ?: title,
                    intent.getStringExtra(EXTRA_INNER_EXTENSION),
                    intent.getStringExtra(EXTRA_PATCH_URI)?.takeIf { it.isNotBlank() })
            }
        } else null
        val gbaTitles = intent.getStringArrayListExtra(EXTRA_GBA_TITLES).orEmpty()
        val gbaUris = intent.getStringArrayListExtra(EXTRA_GBA_URIS).orEmpty()
        val gbaNames = intent.getStringArrayListExtra(EXTRA_GBA_NAMES).orEmpty()
        val gbaInners = intent.getStringArrayListExtra(EXTRA_GBA_INNERS).orEmpty()
        val gbaPatches = intent.getStringArrayListExtra(EXTRA_GBA_PATCHES).orEmpty()
        val gbaCovers = intent.getStringArrayListExtra(EXTRA_GBA_COVERS).orEmpty()
        val gbaGames = gbaTitles.indices.map { i ->
            GbaGameRef(gbaTitles[i], gbaUris.getOrElse(i) { "" },
                gbaNames.getOrElse(i) { gbaTitles[i] },
                gbaInners.getOrElse(i) { "" }.takeIf { it.isNotBlank() },
                gbaPatches.getOrElse(i) { "" }.takeIf { it.isNotBlank() },
                coverPath = gbaCovers.getOrElse(i) { "" }.takeIf { it.isNotBlank() })
        }
        val dsTitles = intent.getStringArrayListExtra(EXTRA_DS_TITLES).orEmpty()
        val dsUris = intent.getStringArrayListExtra(EXTRA_DS_URIS).orEmpty()
        val dsNames = intent.getStringArrayListExtra(EXTRA_DS_NAMES).orEmpty()
        val dsGames = dsTitles.indices.mapNotNull { i ->
            val u = dsUris.getOrElse(i) { "" }; if (u.isBlank()) null else Rom(
                name = dsTitles[i], developerName = "", fileName = dsNames.getOrElse(i) { dsTitles[i] },
                uri = Uri.parse(u), parentTreeUri = null, config = RomConfig(),
                isDsiWareTitle = false, retroAchievementsHash = "")
        }
        setContent {
            MelonTheme {
                MultiplayerScreen(
                    viewModel = viewModel,
                    pad = pad,
                    actions = actions,
                    pendingJoin = intent.getStringExtra(EXTRA_JOIN),
                    initialRomUri = initialRomUri,
                    localCreate = localCreate,
                    preselectGba = preselectGba,
                    gbaGames = gbaGames,
                    dsGames = dsGames,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        externalInfo.attach()
        externalInfo.setContent { MultiplayerExternalInfo(viewModel) }
    }

    override fun onStop() {
        externalInfo.detach()
        super.onStop()
    }

    companion object {
        const val EXTRA_JOIN = "join"
        const val EXTRA_ROM_URI = "rom_uri"
        const val EXTRA_LOCAL_CREATE = "local_create"
        const val EXTRA_CORE = "core"
        const val EXTRA_ROM_TITLE = "rom_title"
        const val EXTRA_ROM_NAME = "rom_name"
        const val EXTRA_INNER_EXTENSION = "inner_extension"
        const val EXTRA_PATCH_URI = "patch_uri"
        const val EXTRA_GBA_TITLES = "gba_titles"
        const val EXTRA_GBA_URIS = "gba_uris"
        const val EXTRA_GBA_NAMES = "gba_names"
        const val EXTRA_GBA_INNERS = "gba_inners"
        const val EXTRA_GBA_PATCHES = "gba_patches"
        const val EXTRA_GBA_COVERS = "gba_covers"
        const val EXTRA_DS_TITLES = "ds_titles"
        const val EXTRA_DS_URIS = "ds_uris"
        const val EXTRA_DS_NAMES = "ds_names"
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> return super.dispatchKeyEvent(KeyEvent(event.downTime, event.eventTime, event.action,
                KeyEvent.KEYCODE_DPAD_CENTER, event.repeatCount, event.metaState, event.deviceId, event.scanCode, event.flags, event.source))
            KeyEvent.KEYCODE_BUTTON_B -> {
                if (event.action == KeyEvent.ACTION_UP) onBackPressedDispatcher.onBackPressed()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2 -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) pad.tryEmit(event.keyCode)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
