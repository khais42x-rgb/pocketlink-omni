package dev.neofodere.agba.emulator

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.input.InputManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.neofodere.agba.BaseActivity
import dev.neofodere.agba.R
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Keys
import dev.neofodere.agba.core.NativeCore
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.OrientationMode
import dev.neofodere.agba.data.PadAction
import dev.neofodere.agba.data.Renderer
import dev.neofodere.agba.data.Settings
import dev.neofodere.agba.data.StateStore
import dev.neofodere.agba.settings.CheatsActivity
import dev.neofodere.agba.settings.Page
import dev.neofodere.agba.settings.SettingsActivity
import dev.neofodere.agba.ui.AccentGreen
import dev.neofodere.agba.ui.AgbaTheme
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EmulatorActivity : BaseActivity(), SensorEventListener {
    private lateinit var settings: Settings
    private lateinit var game: Game
    private lateinit var screenView: GameScreen
    private lateinit var surface: View
    private lateinit var controls: ControlsView
    private lateinit var sensors: SensorManager

    private var loaded = false
    private var destroyed = false
    private var resumed = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private var screen by mutableStateOf(MenuScreen.NONE)
    private var editing by mutableStateOf(false)
    private var selectedControl by mutableStateOf<Control?>(null)
    private var controlsLinked by mutableStateOf(true)
    private var fastForwardLocked by mutableStateOf(false)
    private var mutedState by mutableStateOf(false)
    private var solarOnState by mutableStateOf(false)
    private var rewindLocked = false
    private var framesPerSecond by mutableIntStateOf(0)
    private var showFps by mutableStateOf(false)
    private var slotRevision by mutableIntStateOf(0)
    private var playTimeMs by mutableLongStateOf(0L)
    private var activeSessionStartMs = 0L

    private var hasSecondPlayer by mutableStateOf(false)
    private var activePlayer by mutableIntStateOf(0)
    private var player2Game by mutableStateOf<Game?>(null)
    private var pickingPlayer2 by mutableStateOf(false)

    private var touchKeys = 0
    private var padKeys = 0
    private var axisKeys = 0
    private var fastForwardPad = false
    private var rewindTouch = false
    private var rewindPad = false
    private var bindings: Map<Int, List<PadAction>> = emptyMap()

    private var saveImportUri by mutableStateOf<Uri?>(null)

    private val eReaderPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) queueEReaderCard(uri)
    }
    private val saveImportPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (activeSaveFile().exists()) saveImportUri = uri else importSave(uri)
        }
    }
    private val saveExportPicker = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) exportSave(uri)
    }

    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = updateGamepadState()
        override fun onInputDeviceRemoved(deviceId: Int) = updateGamepadState()
        override fun onInputDeviceChanged(deviceId: Int) = updateGamepadState()
    }

    private var accelX = 0f
    private var accelY = 0f
    private var gyroZ = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = app.settings
        controlsLinked = settings.linkSelectStart
        mutedState = settings.mute
        solarOnState = settings.solarLevel > 0
        val found = intent.getStringExtra(EXTRA_GAME)?.let(app.library::find)
        if (found == null) {
            Toast.makeText(this, R.string.game_not_found, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        game = found
        playTimeMs = app.library.playStats()[game.id]?.playTimeMs ?: 0L
        sensors = getSystemService(SensorManager::class.java)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        buildContent()
        configureWindow()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = handleBack()
        })
        startGame()
        pollRumble()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val requested = intent.getStringExtra(EXTRA_GAME)
        if (requested != null && requested != game.id) {
            setIntent(intent)
            recreate()
        }
    }

    private fun buildContent() {
        screenView = if (settings.renderer == Renderer.SOFTWARE) SoftwareScreen(this) else GlScreen(this)
        screenView.onFrameRate = { framesPerSecond = it }
        surface = screenView.view
        controls = ControlsView(this, game.platform, settings).apply {
            onKeys = { touchKeys = it; pushKeys() }
            onMenu = { openWheel() }
            onRewind = { rewindTouch = it; updateRewind() }
            onFastForward = {
                fastForwardLocked = !fastForwardLocked
                updateFastForward()
            }
            onSelectionChanged = { selectedControl = it }
        }
        val overlay = ComposeView(this).apply {
            setContent { AgbaTheme { Overlay() } }
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(BLACK)
            addView(surface, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(controls, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                applyScaling()
            }
        }
        surface.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            applyScaling()
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.systemBars())
            val lp = surface.layoutParams as FrameLayout.LayoutParams
            if (lp.leftMargin != cutout.left || lp.topMargin != cutout.top ||
                lp.rightMargin != cutout.right || lp.bottomMargin != cutout.bottom
            ) {
                lp.setMargins(cutout.left, cutout.top, cutout.right, cutout.bottom)
                surface.layoutParams = lp
                surface.requestLayout()
            }
            insets
        }
        setContentView(root)
    }

    private fun configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun startGame() {
        lifecycleScope.launch {
            val rom = app.library.openRom(game)
            if (rom == null) {
                failAndClose(R.string.rom_open_failed)
                return@launch
            }
            val patch = app.library.openPatch(game)
            settings.pushToCore()
            val savePath = app.states.saveFile(game.id).path

            val wantsLocalLink = settings.linkMode == "LOCAL" && game.platform == Platform.GBA
            if (settings.linkMode == "LOCAL" && game.platform != Platform.GBA) {
                Toast.makeText(this@EmulatorActivity, R.string.local_link_gba_only, Toast.LENGTH_SHORT).show()
            }

            val chosenP2 = if (wantsLocalLink) {
                settings.linkLocalGameId?.let(app.library::find)?.takeIf { it.platform == Platform.GBA } ?: game
            } else {
                null
            }

            val result = if (wantsLocalLink && chosenP2 != null) {
                val rom2 = app.library.openRom(chosenP2)
                if (rom2 != null) {
                    val patch2 = app.library.openPatch(chosenP2)
                    val savePath2 = app.states.p2SaveFile(chosenP2.id).path
                    withContext(NonCancellable + Dispatchers.Default) {
                        NativeCore.loadLocal(rom, patch, savePath, rom2, patch2, savePath2)
                    }
                } else {
                    withContext(NonCancellable + Dispatchers.Default) {
                        NativeCore.load(rom, patch, savePath)
                    }
                }
            } else {
                withContext(NonCancellable + Dispatchers.Default) {
                    NativeCore.load(rom, patch, savePath)
                }
            }

            if (destroyed) {
                NativeCore.shutdown()
                return@launch
            }
            if (result != NativeCore.RESULT_OK) {
                failAndClose(if (result == NativeCore.RESULT_ROM_INVALID) R.string.rom_invalid else R.string.core_failed)
                return@launch
            }
            NativeCore.start()
            loaded = true
            hasSecondPlayer = NativeCore.hasSecondPlayer()
            activePlayer = NativeCore.activePlayer()
            player2Game = if (hasSecondPlayer) chosenP2 else null
            applyCheats()
            if (!hasSecondPlayer) {
                val auto = app.states.autoFile(game.id)
                if (settings.resumeState && auto.exists()) NativeCore.loadState(auto.path)
            }
            applyLiveSettings()
            updatePaused()
            updateLinkLocks()
        }
    }

    private fun failAndClose(@StringRes message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        screenView.onResume()
        configureWindow()
        applyLiveSettings()
        registerSensors()
        getSystemService(InputManager::class.java).registerInputDeviceListener(inputListener, null)
        updateGamepadState()
        updatePaused()
        updateLinkLocks()
    }

    override fun onPause() {
        getSystemService(InputManager::class.java).unregisterInputDeviceListener(inputListener)
        resumed = false
        releaseInputs()
        sensors.unregisterListener(this)
        screenView.onPause()
        updatePaused()
        releaseLinkLocks()
        if (loaded && !hasSecondPlayer && settings.resumeState) {
            NativeCore.saveState(app.states.autoFile(game.id).path)
        }
        super.onPause()
    }

    override fun onDestroy() {
        releaseLinkLocks()
        flushPlayTime()
        destroyed = true
        if (loaded) {
            loaded = false
            NativeCore.shutdown()
        }
        super.onDestroy()
    }

    private fun updateLinkLocks() {
        val wantRemoteLinkLocks = resumed && loaded && !destroyed && !hasSecondPlayer &&
            game.platform == Platform.GBA &&
            (settings.linkMode == "REMOTE" || settings.linkMode == "ONLINE")
        if (wantRemoteLinkLocks) {
            acquireLinkLocks()
        } else {
            releaseLinkLocks()
        }
    }

    private fun acquireLinkLocks() {
        var acquiredAny = false
        if (wakeLock == null) {
            val pm = applicationContext.getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aGBA:RemoteLinkWakeLock")?.apply {
                setReferenceCounted(false)
            }
        }
        if (wakeLock?.isHeld == false) {
            wakeLock?.acquire(4 * 60 * 60 * 1000L)
            acquiredAny = true
        }

        val wifiMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        if (wifiLock == null) {
            val wm = applicationContext.getSystemService(WifiManager::class.java)
            wifiLock = wm?.createWifiLock(wifiMode, "aGBA:RemoteLinkWifiLock")?.apply {
                setReferenceCounted(false)
            }
        }
        if (wifiLock?.isHeld == false) {
            wifiLock?.acquire()
            acquiredAny = true
        }
        if (acquiredAny) {
            val modeName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "WIFI_MODE_FULL_LOW_LATENCY"
            } else {
                "WIFI_MODE_FULL_HIGH_PERF"
            }
            Log.i("aGBA-LT", "Acquired WakeLock + WifiLock ($modeName) linkMode=${settings.linkMode}")
        }
    }

    private fun releaseLinkLocks() {
        var releasedAny = false
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
            releasedAny = true
        }
        if (wifiLock?.isHeld == true) {
            wifiLock?.release()
            releasedAny = true
        }
        if (releasedAny) {
            Log.i("aGBA-LT", "Released WakeLock + WifiLock")
        }
    }

    private fun applyLiveSettings() {
        settings.pushToCore()
        showFps = settings.showFps
        mutedState = settings.mute
        solarOnState = settings.solarLevel > 0
        requestedOrientation = when (settings.orientation) {
            OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
        }
        applyScaling()
        screenView.filter = settings.filter
        controls.visibility = if (settings.touchControls) View.VISIBLE else View.GONE
        controls.rewindAvailable = settings.rewindSeconds > 0 && !hasSecondPlayer
        controls.refreshStyle()
        updateGamepadState()
        bindings = PadAction.entries
            .filter { settings.padBinding(it) != KeyEvent.KEYCODE_UNKNOWN }
            .groupBy { settings.padBinding(it) }
        if (loaded) {
            NativeCore.setGbPalette(settings.gbPalette)
            applyCheats()
            updateLinkLocks()
        }
    }

    private fun gamepadConnected(): Boolean = InputDevice.getDeviceIds().any { id ->
        val device = InputDevice.getDevice(id) ?: return@any false
        val sources = device.sources
        !device.isVirtual && (
            sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
                sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
            )
    }

    private fun updateGamepadState() {
        if (!::controls.isInitialized) return
        controls.gamepadHidden = settings.hideOnGamepad && gamepadConnected()
        applyScaling()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        configureWindow()
        applyScaling()
    }

    private fun applyScaling() {
        if (!::screenView.isInitialized || !::surface.isInitialized) return
        val portrait = if (surface.width > 0 && surface.height > 0) {
            surface.height > surface.width
        } else {
            resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
        val mode = if (portrait) settings.scalePortrait else settings.scaleLandscape
        screenView.topAligned = portrait
        screenView.scaleMode = mode
        screenView.safeInsets = Rect(0, 0, 0, 0)
    }

    private fun activeGame(): Game =
        if (activePlayer == 1) (player2Game ?: game) else game

    private fun activeStateKey(): String =
        if (activePlayer == 1) "${activeGame().id}_p2" else game.id

    private fun activeSaveFile(): File =
        if (activePlayer == 1) app.states.p2SaveFile(activeGame().id) else app.states.saveFile(game.id)

    private fun applyCheats() {
        val cheats = app.cheats.load(activeGame().id)
        NativeCore.setCheats(
            cheats.map { it.name }.toTypedArray(),
            cheats.map { it.code }.toTypedArray(),
            cheats.map { it.enabled }.toBooleanArray(),
        )
    }

    private fun flushPlayTime() {
        if (activeSessionStartMs > 0L) {
            val delta = (System.currentTimeMillis() - activeSessionStartMs).coerceAtLeast(0L)
            activeSessionStartMs = 0L
            if (delta > 0L) {
                app.library.addPlayTime(game.id, delta)
                playTimeMs += delta
            }
        }
    }

    private fun updatePaused() {
        if (!loaded) return
        val shouldPause = !resumed || (screen != MenuScreen.NONE && screen != MenuScreen.WHEEL) || editing
        if (shouldPause) {
            flushPlayTime()
        } else if (activeSessionStartMs == 0L) {
            activeSessionStartMs = System.currentTimeMillis()
        }
        screenView.setPaused(shouldPause)
        NativeCore.setPaused(shouldPause)
    }

    private fun pushKeys() {
        NativeCore.setKeys(touchKeys or padKeys or axisKeys)
    }

    private fun updateFastForward() {
        controls.fastForwardActive = fastForwardLocked
        NativeCore.setFastForward(fastForwardPad || fastForwardLocked)
    }

    private fun updateRewind() {
        NativeCore.setRewinding(rewindTouch || rewindPad || rewindLocked)
    }

    private fun releaseInputs() {
        touchKeys = 0
        padKeys = 0
        axisKeys = 0
        fastForwardPad = false
        rewindTouch = false
        rewindPad = false
        if (loaded) {
            pushKeys()
            updateFastForward()
            updateRewind()
        }
    }

    private fun openWheel() {
        padKeys = 0
        axisKeys = 0
        if (loaded) pushKeys()
        screen = MenuScreen.WHEEL
        updatePaused()
    }

    private fun openMenu() {
        padKeys = 0
        axisKeys = 0
        if (loaded) pushKeys()
        screen = MenuScreen.MAIN
        updatePaused()
    }

    private fun closeMenu() {
        screen = MenuScreen.NONE
        updatePaused()
    }

    private fun handleBack() {
        when {
            pickingPlayer2 -> pickingPlayer2 = false
            editing -> stopEditing()
            screen == MenuScreen.WHEEL -> closeMenu()
            screen == MenuScreen.MAIN -> closeMenu()
            screen != MenuScreen.NONE -> screen = MenuScreen.MAIN
            else -> openMenu()
        }
    }

    private fun switchActivePlayer() {
        if (!loaded || !hasSecondPlayer) return
        releaseInputs()
        val next = if (activePlayer == 0) 1 else 0
        NativeCore.setActivePlayer(next)
        activePlayer = NativeCore.activePlayer()
        slotRevision++
        applyCheats()
        Toast.makeText(this, getString(R.string.player_n, activePlayer + 1), Toast.LENGTH_SHORT).show()
    }

    private fun loadSecondPlayerRom(selected: Game) {
        if (!loaded || game.platform != Platform.GBA || selected.platform != Platform.GBA) {
            Toast.makeText(this, R.string.local_link_gba_only, Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            val rom2 = app.library.openRom(selected)
            if (rom2 == null) {
                Toast.makeText(this@EmulatorActivity, R.string.rom_open_failed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val patch2 = app.library.openPatch(selected)
            val savePath2 = app.states.p2SaveFile(selected.id).path
            val status = withContext(NonCancellable + Dispatchers.Default) {
                NativeCore.loadPlayer2(rom2, patch2, savePath2)
            }
            if (status == NativeCore.RESULT_OK) {
                settings.linkMode = "LOCAL"
                settings.linkLocalGameId = selected.id
                hasSecondPlayer = NativeCore.hasSecondPlayer()
                player2Game = selected
                controls.rewindAvailable = false
                Toast.makeText(
                    this@EmulatorActivity,
                    "${getString(R.string.link_local)}: ${selected.title}",
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                Toast.makeText(this@EmulatorActivity, R.string.core_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startEditing() {
        closeMenu()
        editing = true
        controls.editMode = true
        updatePaused()
    }

    private fun stopEditing() {
        controls.editMode = false
        controls.persist()
        editing = false
        updatePaused()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!loaded || screen != MenuScreen.NONE || editing) return super.dispatchKeyEvent(event)
        val actions = bindings[event.keyCode] ?: return super.dispatchKeyEvent(event)
        val inputSources = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_DPAD or InputDevice.SOURCE_KEYBOARD
        if (event.source and inputSources == 0) return super.dispatchKeyEvent(event)
        if (event.repeatCount == 0) {
            val down = event.action == KeyEvent.ACTION_DOWN
            actions.forEach { handlePad(it, down) }
        }
        return true
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val joystick = event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
        if (!loaded || screen != MenuScreen.NONE || editing || !joystick || event.action != MotionEvent.ACTION_MOVE) {
            return super.dispatchGenericMotionEvent(event)
        }
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val x = if (abs(hatX) > AXIS_THRESHOLD) hatX else event.getAxisValue(MotionEvent.AXIS_X)
        val y = if (abs(hatY) > AXIS_THRESHOLD) hatY else event.getAxisValue(MotionEvent.AXIS_Y)
        var keys = 0
        if (x > AXIS_THRESHOLD) keys = keys or Keys.RIGHT
        if (x < -AXIS_THRESHOLD) keys = keys or Keys.LEFT
        if (y > AXIS_THRESHOLD) keys = keys or Keys.DOWN
        if (y < -AXIS_THRESHOLD) keys = keys or Keys.UP
        if (keys != axisKeys) {
            axisKeys = keys
            pushKeys()
        }
        return true
    }

    private fun handlePad(action: PadAction, down: Boolean) {
        when (action) {
            PadAction.FAST_FORWARD -> {
                fastForwardPad = down
                updateFastForward()
            }
            PadAction.REWIND -> {
                rewindPad = down
                updateRewind()
            }
            PadAction.MENU -> if (down) openMenu()
            PadAction.QUICK_SAVE -> if (down) quickSave()
            PadAction.QUICK_LOAD -> if (down) quickLoad()
            else -> {
                padKeys = if (down) padKeys or action.gameKey else padKeys and action.gameKey.inv()
                pushKeys()
            }
        }
    }

    private fun registerSensors() {
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
            sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        val light = sensors.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (settings.lightSensor && light != null) {
            sensors.registerListener(this, light, SensorManager.SENSOR_DELAY_NORMAL)
        } else if (loaded) {
            NativeCore.setLuxIndex(settings.solarLevel)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!loaded) return
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                when (displayRotation()) {
                    Surface.ROTATION_90 -> { accelX = -y; accelY = x }
                    Surface.ROTATION_180 -> { accelX = -x; accelY = -y }
                    Surface.ROTATION_270 -> { accelX = y; accelY = -x }
                    else -> { accelX = x; accelY = y }
                }
                NativeCore.setSensors(accelX, accelY, gyroZ)
            }
            Sensor.TYPE_GYROSCOPE -> {
                gyroZ = event.values[2]
                NativeCore.setSensors(accelX, accelY, gyroZ)
            }
            Sensor.TYPE_LIGHT -> NativeCore.setLuxSensor(event.values[0], true)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun displayRotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }

    private fun pollRumble() {
        val vibrator = getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(RUMBLE_POLL_MS)
                    if (!loaded || !settings.rumble || screen != MenuScreen.NONE) continue
                    val level = NativeCore.rumbleLevel()
                    if (level > RUMBLE_THRESHOLD) {
                        val amplitude = (level * 255).toInt().coerceIn(1, 255)
                        vibrator.vibrate(VibrationEffect.createOneShot(RUMBLE_PULSE_MS, amplitude))
                    }
                }
            }
        }
    }

    private fun queueEReaderCard(uri: Uri) {
        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }.orEmpty()
        if (!name.endsWith(".raw", ignoreCase = true) && !name.endsWith(".bin", ignoreCase = true)) {
            Toast.makeText(this, R.string.ereader_failed, Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            val queued = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    NativeCore.queueEReaderCard(bytes)
                }.getOrDefault(false)
            }
            Toast.makeText(this@EmulatorActivity, if (queued) R.string.ereader_queued else R.string.ereader_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun importSave(uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            val imported = runCatching {
                val target = activeSaveFile()
                contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Could not open selected save")
                NativeCore.loadSaveFile(target.path)
            }.getOrDefault(false)
            runOnUiThread {
                Toast.makeText(this@EmulatorActivity, if (imported) R.string.save_imported else R.string.save_file_missing, Toast.LENGTH_LONG).show()
                saveImportUri = null
            }
        }
    }

    private fun exportSave(uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            val exported = runCatching {
                val source = activeSaveFile()
                if (!source.isFile) error("No save")
                contentResolver.openOutputStream(uri)?.use { output ->
                    source.inputStream().use { it.copyTo(output) }
                } ?: error("Could not open destination")
            }.isSuccess
            runOnUiThread {
                Toast.makeText(this@EmulatorActivity, if (exported) R.string.save_exported else R.string.save_file_missing, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun slotFile(slot: Int): File = app.states.slotFile(activeStateKey(), slot)

    private fun saveSlot(slot: Int) {
        if (!NativeCore.saveState(slotFile(slot).path)) {
            Toast.makeText(this, R.string.state_save_failed, Toast.LENGTH_SHORT).show()
            return
        }
        screenView.snapshot()?.let { writePng(it, app.states.thumbnailFile(activeStateKey(), slot)) }
        slotRevision++
        Toast.makeText(this, R.string.state_saved, Toast.LENGTH_SHORT).show()
    }

    private fun loadSlot(slot: Int): Boolean {
        val file = slotFile(slot)
        val ok = file.exists() && NativeCore.loadState(file.path)
        Toast.makeText(this, if (ok) R.string.state_loaded else R.string.state_load_failed, Toast.LENGTH_SHORT).show()
        return ok
    }

    private fun quickSave() {
        saveSlot(QUICK_SLOT)
    }

    private fun quickLoad() {
        loadSlot(QUICK_SLOT)
    }

    private fun writePng(bitmap: Bitmap, file: File) {
        runCatching { FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private fun takeScreenshot() {
        val snapshot = screenView.snapshot()
        if (snapshot == null) {
            Toast.makeText(this, R.string.no_frame, Toast.LENGTH_SHORT).show()
            return
        }
        val scaled = Bitmap.createScaledBitmap(snapshot, snapshot.width * SCREENSHOT_SCALE, snapshot.height * SCREENSHOT_SCALE, false)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "${activeGame().title.replace(Regex("[^A-Za-z0-9._-]"), "_")}_$stamp.png"
        val saved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/aGBA")
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                contentResolver.openOutputStream(uri)!!.use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } else {
                val dir = File(getExternalFilesDir(null) ?: filesDir, "agba/screenshots").apply { mkdirs() }
                FileOutputStream(File(dir, name)).use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }.isSuccess
        Toast.makeText(this, if (saved) R.string.screenshot_saved else R.string.screenshot_failed, Toast.LENGTH_SHORT).show()
    }

    private fun buildSlots(): List<SlotInfo> = (1..StateStore.SLOT_COUNT).map { slot ->
        val file = slotFile(slot)
        SlotInfo(
            slot = slot,
            modified = if (file.exists()) file.lastModified() else null,
            thumbnail = app.states.thumbnailFile(activeStateKey(), slot).takeIf { it.exists() }?.let { decodeThumbnail(it.path) },
        )
    }

    private fun resetGame() {
        NativeCore.reset()
        closeMenu()
    }

    private fun menuActions() = MenuActions(
        onResume = ::closeMenu,
        onOpenWheel = { screen = MenuScreen.WHEEL; updatePaused() },
        onOpenMain = { screen = MenuScreen.MAIN; updatePaused() },
        onShowSlots = { screen = it },
        onBackToMain = { screen = MenuScreen.MAIN },
        onSlot = { target, slot ->
            if (target == MenuScreen.SAVE) {
                saveSlot(slot)
                closeMenu()
            } else if (loadSlot(slot)) {
                closeMenu()
            }
        },
        onQuickSave = {
            quickSave()
            closeMenu()
        },
        onQuickLoad = {
            if (loadSlot(QUICK_SLOT)) closeMenu()
        },
        onReset = ::resetGame,
        onToggleFastForward = {
            fastForwardLocked = !fastForwardLocked
            updateFastForward()
        },
        onToggleRewind = {
            rewindLocked = !rewindLocked
            updateRewind()
        },
        onToggleMute = {
            settings.mute = !settings.mute
            mutedState = settings.mute
            settings.pushToCore()
        },
        onToggleFps = {
            showFps = !showFps
            settings.showFps = showFps
        },
        onToggleSolar = {
            settings.solarLevel = if (settings.solarLevel > 0) 0 else 10
            solarOnState = settings.solarLevel > 0
            NativeCore.setLuxIndex(settings.solarLevel)
        },
        onAccessory = { eReaderPicker.launch(arrayOf("*/*")) },
        onImportSave = { saveImportPicker.launch(arrayOf("application/octet-stream", "application/x-srm", "*/*")) },
        onExportSave = {
            val suffix = if (activePlayer == 1) "_p2.sav" else ".sav"
            saveExportPicker.launch(activeGame().title.replace('/', '_').replace(92.toChar(), '_') + suffix)
        },
        onLink = { startActivity(SettingsActivity.intentFor(this, Page.MULTIPLAYER)) },
        onSwitchPlayer = ::switchActivePlayer,
        onPickPlayer2 = { pickingPlayer2 = true },
        onScreenshot = {
            takeScreenshot()
            closeMenu()
        },
        onCheats = { startActivity(CheatsActivity.intentFor(this, activeGame().id)) },
        onSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
        onEditControls = ::startEditing,
        onToggleControls = { controls.gamepadHidden = !controls.gamepadHidden },
        onQuit = ::finish,
    )

    @Composable
    private fun Overlay() {
        LaunchedEffect(screen) { controls.visibility = if (screen == MenuScreen.NONE && settings.touchControls) View.VISIBLE else View.GONE }
        Box(modifier = Modifier.fillMaxSize()) {
            if (hasSecondPlayer && screen == MenuScreen.NONE) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .clickable { switchActivePlayer() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.active_player_badge, activePlayer + 1),
                        color = AccentGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (showFps && screen == MenuScreen.NONE) {
                Text(
                    text = "$framesPerSecond FPS",
                    fontSize = 11.sp,
                    color = Color(0xFFD4D4D8),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x9918181B))
                        .border(1.dp, Color(0x409A9AA0), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            if (screen == MenuScreen.NONE && !editing) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 8.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            fastForwardLocked = !fastForwardLocked
                            updateFastForward()
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (fastForwardLocked) AccentGreen else Color(0xFF9A9AA0).copy(alpha = 0.55f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_gamepad),
                            contentDescription = "Fast Forward",
                            tint = if (fastForwardLocked) Color.White else Color(0xFF222226),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (screen == MenuScreen.NONE && settings.touchControls && !editing) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                ) {
                    val maxHeight = constraints.maxHeight.toFloat()
                    val maxWidth = constraints.maxWidth.toFloat()
                    val isLandscape = maxWidth > maxHeight
                    val fraction = if (isLandscape) 0.35f else 0.30f
                    val density = LocalDensity.current.density
                    val tabWidth = 26f * density
                    val tabHeight = 52f * density
                    val tabX = maxWidth - tabWidth
                    val targetTopY = maxHeight * fraction - tabWidth

                    val placements = remember(controls) { controls.currentPlacements() }

                    val minY = maxHeight * 0.20f
                    val maxY = maxHeight * 0.80f

                    var chosenTopY = targetTopY
                    val stepPx = 8f * density
                    var foundFree = false
                    var step = 0f

                    while (!foundFree && step <= maxHeight * 0.3f) {
                        for (sign in listOf(0f, 1f, -1f)) {
                            if (sign == 0f && step > 0f) continue
                            val candidateTopY = targetTopY + sign * step
                            if (candidateTopY < minY || candidateTopY + tabHeight > maxY) continue

                            val tabRect = android.graphics.RectF(tabX, candidateTopY, tabX + tabWidth, candidateTopY + tabHeight)
                            var colliding = false

                            val expand24 = 24f * density
                            placements.forEach { (_, placement) ->
                                if (placement.visible) {
                                    val cx = placement.x * maxWidth
                                    val cy = placement.y * maxHeight
                                    val half = 44f * density * placement.scale
                                    val rect = android.graphics.RectF(cx - half - expand24, cy - half - expand24, cx + half + expand24, cy + half + expand24)
                                    if (android.graphics.RectF.intersects(tabRect, rect)) {
                                        colliding = true
                                    }
                                }
                            }

                            if (!colliding) {
                                chosenTopY = candidateTopY
                                foundFree = true
                                break
                            }
                        }
                        if (foundFree) break
                        step += stepPx
                    }

                    val offsetY = chosenTopY - (maxHeight / 2f - tabWidth)
                    val offsetYDp = with(LocalDensity.current) { offsetY.toDp() }

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset(y = offsetYDp)
                            .size(width = 26.dp, height = 52.dp)
                            .clip(RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp, topEnd = 0.dp, bottomEnd = 0.dp))
                            .background(Color(0xFF2A2833).copy(alpha = 0.85f))
                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp, topEnd = 0.dp, bottomEnd = 0.dp))
                            .clickable { openWheel() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron),
                            contentDescription = "Open Wheel",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer(scaleX = -1f),
                        )
                    }
                }
            }
            if (screen != MenuScreen.NONE) {
                val slots = remember(screen, slotRevision, activePlayer) { buildSlots() }
                val actions = remember { menuActions() }
                val shownGame = activeGame()
                val cover by produceState<ImageBitmap?>(null, shownGame.id) {
                    value = withContext(Dispatchers.IO) { app.library.loadCover(shownGame.id, COVER_SIZE)?.asImageBitmap() }
                }
                PauseMenu(
                    screen = screen,
                    title = shownGame.title,
                    platform = shownGame.platform,
                    cover = cover,
                    playTimeMs = playTimeMs,
                    fastForwardLocked = fastForwardLocked,
                    muted = mutedState,
                    showFps = showFps,
                    solarOn = solarOnState,
                    hasSecondPlayer = hasSecondPlayer,
                    activePlayer = activePlayer,
                    slots = slots,
                    actions = actions,
                )
            }
            if (editing) {
                EditBar(
                    selected = selectedControl,
                    linked = controlsLinked,
                    onToggleLink = {
                        controls.toggleStartSelectLink()
                        controlsLinked = settings.linkSelectStart
                    },
                    onSmaller = { controls.adjustScale(-SCALE_STEP) },
                    onLarger = { controls.adjustScale(SCALE_STEP) },
                    onToggleVisible = controls::toggleSelectedVisibility,
                    onReset = controls::resetLayout,
                    onDone = ::stopEditing,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (pickingPlayer2) {
                val currentGame = activeGame()
                val gbaGames = remember {
                    app.library.cachedGames().filter { candidate ->
                        candidate.platform == Platform.GBA &&
                        candidate.id != currentGame.id &&
                        candidate.uri != currentGame.uri &&
                        !candidate.title.equals(currentGame.title, ignoreCase = true)
                    }
                }
                AlertDialog(
                    onDismissRequest = { pickingPlayer2 = false },
                    title = { Text(stringResource(R.string.load_player_2), fontWeight = FontWeight.Bold) },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            gbaGames.forEach { candidate ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            pickingPlayer2 = false
                                            loadSecondPlayerRom(candidate)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = candidate.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { pickingPlayer2 = false }) { Text(stringResource(R.string.close)) }
                    },
                )
            }
            saveImportUri?.let { uri ->
                AlertDialog(
                    onDismissRequest = { saveImportUri = null },
                    title = { Text(stringResource(R.string.import_save)) },
                    text = { Text(stringResource(R.string.replace_save_confirm)) },
                    confirmButton = {
                        TextButton(onClick = { importSave(uri) }) { Text(stringResource(R.string.save)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { saveImportUri = null }) { Text(stringResource(R.string.cancel)) }
                    },
                )
            }
        }
    }

    companion object {
        private const val EXTRA_GAME = "dev.neofodere.agba.GAME"
        private const val ACTION_PLAY = "dev.neofodere.agba.PLAY"
        private const val BLACK = 0xFF000000.toInt()
        private const val QUICK_SLOT = 0
        private const val AXIS_THRESHOLD = 0.5f
        private const val RUMBLE_POLL_MS = 40L
        private const val RUMBLE_PULSE_MS = 60L
        private const val RUMBLE_THRESHOLD = 0.05f
        private const val SCREENSHOT_SCALE = 4
        private const val SCALE_STEP = 0.1f
        private const val COVER_SIZE = 160

        fun intentFor(context: Context, gameId: String): Intent =
            Intent(context, EmulatorActivity::class.java)
                .setAction(ACTION_PLAY)
                .putExtra(EXTRA_GAME, gameId)
    }
}
