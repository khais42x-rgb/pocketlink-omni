package me.magnum.melonds.multiplayer.phantom

import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.ServiceConnection
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.magnum.melonds.R
import me.magnum.melonds.extensions.parcelable
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.repositories.RomsRepository
import me.magnum.melonds.multiplayer.MultiplayerSession
import me.magnum.melonds.parcelables.RomParcelable
import me.magnum.melonds.ui.emulator.EmulatorActivity
import java.io.File
import javax.inject.Inject

private fun phantomForegroundServiceType(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
    } else {
        0
    }

class PhantomCoordinatorService : Service() {
    override fun onBind(intent: Intent): IBinder? = intent.extras?.getBinder(PhantomPlayer.OWNER)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelId = "phantom_multiplayer"
            val channel = android.app.NotificationChannel(channelId, "Multiplayer Session", android.app.NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(android.app.NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
            val notification = android.app.Notification.Builder(this, channelId)
                .setContentTitle("FunDS Multiplayer Active")
                .setContentText("Trading session running in background")
                .setSmallIcon(R.mipmap.ic_launcher)
                .build()
            ServiceCompat.startForeground(this, 1001, notification, phantomForegroundServiceType())
        }
        return START_NOT_STICKY
    }
}

abstract class PhantomPlayerService : Service() {
    override fun onBind(intent: Intent): IBinder = Binder()
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelId = "phantom_multiplayer"
            val channel = android.app.NotificationChannel(channelId, "Multiplayer Session", android.app.NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(android.app.NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
            val notification = android.app.Notification.Builder(this, channelId)
                .setContentTitle("FunDS Multiplayer Active")
                .setContentText("Player session running in background")
                .setSmallIcon(R.mipmap.ic_launcher)
                .build()
            ServiceCompat.startForeground(this, 1002, notification, phantomForegroundServiceType())
        }
        return START_NOT_STICKY
    }
}

class PhantomPrimaryService : PhantomPlayerService()
class PhantomPeerService : PhantomPlayerService()

@AndroidEntryPoint
class PhantomActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_TRADE_WITH_SECOND_SAVE = "trade_with_second_save"
    }

    @Inject lateinit var saves: PhantomSaves
    @Inject lateinit var romsRepository: RomsRepository
    @Inject lateinit var romSaveFileManager: me.magnum.melonds.impl.RomSaveFileManager
    private val rom by lazy { checkNotNull(intent.extras?.parcelable<RomParcelable>(EmulatorActivity.KEY_ROM)).rom }
    private var peerRom: Rom? = null
    private var peerRomAccessUri: Uri? = null
    private val main = Handler(Looper.getMainLooper())
    private val inbox = Messenger(Handler(Looper.getMainLooper()) { msg -> receive(msg); true })
    private val players = arrayOfNulls<Messenger>(2)
    private val bindings = arrayOfNulls<ServiceConnection>(2)
    private val tasks = intArrayOf(-1, -1)
    private val launched = BooleanArray(2)
    private var directory: File? = null
    private val stopped = BooleanArray(2)
    private var closing = false
    private var dialog: AlertDialog? = null
    private var reason: String? = null

    private val peerRomPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            finish()
        } else {
            resolvePeerRom(uri)
        }
    }

    private val peerSavePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            peerRomAccessUri?.let(::releasePeerRomPermission)
            finish()
        } else {
            startSession(uri, true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = FrameLayout(this)
        content.addView(ProgressBar(this), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        setContentView(content)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { end() }
        })
        lifecycleScope.launch {
            try {
                checkIdle()
                val pending = withContext(Dispatchers.IO) { saves.pending(rom) }
                if (pending != null) {
                    directory = pending
                    showResult()
                } else if (intent.getBooleanExtra(EXTRA_TRADE_WITH_SECOND_SAVE, false)) {
                    requestPeerRom()
                } else {
                    startSession(null, false)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { fail(e.localizedMessage) }
        }
    }

    private fun requestPeerRom() {
        lifecycleScope.launch {
            val allRoms = withContext(Dispatchers.IO) { romsRepository.getRoms().first() }
                .filter { !it.isDsiWareTitle }
                .sortedBy { it.name }
            
            if (allRoms.isEmpty()) {
                AlertDialog.Builder(this@PhantomActivity)
                    .setTitle(R.string.phantom_trade_saves)
                    .setMessage(getString(R.string.phantom_peer_rom_invalid))
                    .setPositiveButton(android.R.string.ok) { _, _ -> finish() }
                    .setOnCancelListener { finish() }
                    .show()
                return@launch
            }

            val names = allRoms.map { it.name }.toTypedArray()

            AlertDialog.Builder(this@PhantomActivity)
                .setTitle(getString(R.string.phantom_select_peer_game, rom.name))
                .setItems(names) { _, which ->
                    val selected = allRoms[which]
                    resolvePeerRomInternal(selected)
                }
                .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
                .setOnCancelListener { finish() }
                .show()
        }
    }

    private fun resolvePeerRomInternal(selected: Rom) {
        lifecycleScope.launch {
            try {
                peerRom = selected
                val peerSaveUri = withContext(Dispatchers.IO) { romSaveFileManager.findExistingSaveFile(selected)?.uri }
                if (peerSaveUri != null) {
                    startSession(peerSaveUri, false)
                } else {
                    requestPeerSave(selected)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                fail(e.localizedMessage)
            }
        }
    }

    private fun resolvePeerRom(uri: Uri) {
        lifecycleScope.launch {
            try {
                if (uri != rom.uri) {
                    try {
                        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        peerRomAccessUri = uri
                    } catch (e: SecurityException) {
                        throw IllegalStateException(getString(R.string.phantom_peer_rom_access), e)
                    }
                }
                val selected = withContext(Dispatchers.IO) { romsRepository.getRomAtUri(uri) }
                checkNotNull(selected) { getString(R.string.phantom_peer_rom_invalid) }
                peerRom = selected
                requestPeerSave(selected)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                peerRomAccessUri?.let(::releasePeerRomPermission)
                peerRomAccessUri = null
                fail(e.localizedMessage)
            }
        }
    }

    private fun requestPeerSave(selectedRom: Rom) {
        AlertDialog.Builder(this)
            .setTitle(R.string.phantom_trade_saves)
            .setMessage(getString(R.string.phantom_select_peer_save, selectedRom.name))
            .setPositiveButton(R.string.phantom_choose_save) { _, _ -> peerSavePicker.launch(arrayOf("*/*")) }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                peerRomAccessUri?.let(::releasePeerRomPermission)
                finish()
            }
            .setOnCancelListener {
                peerRomAccessUri?.let(::releasePeerRomPermission)
                finish()
            }
            .show()
    }

    private fun startSession(peerSave: Uri?, fromPicker: Boolean) {
        lifecycleScope.launch {
            try {
                if (peerSave != null && fromPicker) {
                    try {
                        contentResolver.takePersistableUriPermission(
                            peerSave,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                        )
                    } catch (e: SecurityException) {
                        throw IllegalStateException(getString(R.string.phantom_peer_access), e)
                    }
                }
                val selectedPeerRom = peerRom ?: rom
                directory = withContext(Dispatchers.IO) {
                    saves.prepare(rom, peerSave, selectedPeerRom, peerRomAccessUri)
                }
                launchPlayer(0)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (peerSave != null && directory == null && fromPicker) releasePeerSavePermission(peerSave)
                if (directory == null) {
                    peerRomAccessUri?.let(::releasePeerRomPermission)
                    peerRomAccessUri = null
                }
                fail(e.localizedMessage)
            }
        }
    }

    private fun releasePeerRomPermission(uri: Uri) {
        runCatching {
            contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun releasePeerSavePermission(uri: Uri) {
        runCatching {
            contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    private fun checkIdle() {
        val tasks = getSystemService(ActivityManager::class.java).appTasks
        val emulators = setOf(EmulatorActivity::class.java.name, PhantomPrimaryActivity::class.java.name, PhantomPeerActivity::class.java.name)
        check(!MultiplayerSession.active && tasks.none { it.taskInfo?.topActivity?.className in emulators }) {
            getString(R.string.phantom_busy)
        }
    }

    private fun launchPlayer(role: Int) {
        val component = if (role == 0) PhantomPrimaryActivity::class.java else PhantomPeerActivity::class.java
        val playerRom = if (role == 0) rom else peerRom ?: rom
        val args = Bundle().apply {
            putString(PhantomPlayer.SESSION, checkNotNull(directory).name)
            putBinder(PhantomPlayer.OWNER, inbox.binder)
            putParcelable(EmulatorActivity.KEY_ROM, RomParcelable(playerRom))
        }
        val launch = Intent(this, component).putExtras(args).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= 26) {
            options.launchDisplayId = ContextCompat.getDisplayOrDefault(this).displayId
        }
        startActivity(launch, options.toBundle())
        launched[role] = true
        main.postDelayed({
            if (launched[role] && players[role] == null && !isFinishing) {
                reason = getString(R.string.phantom_unavailable)
                launched[role] = false
                end()
            }
        }, 20000)
    }

    private fun receive(msg: Message) {
        val role = msg.arg1
        if (role !in players.indices || directory?.name != msg.data.getString(PhantomPlayer.SESSION)) return
        when (msg.what) {
            PhantomPlayer.ATTACH -> {
                val endpoint = msg.replyTo ?: return
                players[role] = endpoint
                tasks[role] = msg.arg2
                val death = IBinder.DeathRecipient { main.post {
                    if (players[role] === endpoint) {
                        if (!stopped[role] && !closing) reason = getString(R.string.phantom_unavailable)
                        exited(role)
                    }
                } }
                try { endpoint.binder.linkToDeath(death, 0) } catch (_: android.os.RemoteException) { death.binderDied() }
                if (!closing && !bindPlayer(role)) {
                    reason = getString(R.string.phantom_unavailable)
                    end()
                    return
                }
                if (closing) stop(role)
            }
            PhantomPlayer.READY -> if (role == 0 && !closing && !launched[1]) {
                try { launchPlayer(1) } catch (e: Exception) { reason = e.localizedMessage; end() }
            }
            PhantomPlayer.SWITCH -> if (!closing) bringToFront(tasks[1 - role])
            PhantomPlayer.FAST_FORWARD -> if (!closing) {
                val enabled = msg.data.getBoolean("enabled")
                runCatching {
                    players[1 - role]?.send(Message.obtain(null, PhantomPlayer.FAST_FORWARD).apply {
                        data = Bundle().apply { putBoolean("enabled", enabled) }
                    })
                }
            }
            PhantomPlayer.CLOSE -> if (!closing) {
                bringToFront(taskId)
                end()
            }
            PhantomPlayer.ERROR -> { reason = msg.data.getString("detail"); end() }
            PhantomPlayer.CLOSED -> {
                stopped[role] = true
                unbindPlayer(role)
                closing = true
                stop(1 - role)
            }
        }
    }

    private fun exited(role: Int) {
        unbindPlayer(role)
        launched[role] = false
        players[role] = null
        tasks[role] = -1
        end()
    }

    private fun stop(role: Int) {
        try { players[role]?.send(Message.obtain(null, PhantomPlayer.CLOSE)) }
        catch (_: android.os.RemoteException) {
            unbindPlayer(role)
            players[role] = null
            launched[role] = false
        }
    }

    private fun bindPlayer(role: Int): Boolean {
        if (bindings[role] != null) return true
        val type = if (role == 0) PhantomPrimaryService::class.java else PhantomPeerService::class.java
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) = Unit
            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        if (!bindService(Intent(this, type), connection, BIND_AUTO_CREATE)) return false
        bindings[role] = connection
        return true
    }

    private fun unbindPlayer(role: Int) {
        val connection = bindings[role] ?: return
        bindings[role] = null
        unbindService(connection)
    }

    private fun end() {
        closing = true
        players.indices.forEach(::stop)
        if (launched.none { it }) {
            if (directory == null) finish() else showResult()
        }
    }

    private fun bringToFront(target: Int) {
        try {
            getSystemService(ActivityManager::class.java).appTasks.firstOrNull {
                @Suppress("DEPRECATION") val id = it.taskInfo?.id
                id == target
            }?.moveToFront()
        } catch (_: Exception) {}
    }

    private fun showResult() {
        if (isFinishing || dialog?.isShowing == true) return
        bringToFront(taskId)
        val hasSeparatePeerSave = directory?.let(saves::hasSeparatePeerSave) == true
        val body = if (hasSeparatePeerSave) R.string.phantom_result_body_dual else R.string.phantom_result_body
        val keepLabel = if (hasSeparatePeerSave) R.string.phantom_keep_both else R.string.phantom_keep
        dialog = AlertDialog.Builder(this)
            .setTitle(R.string.phantom_result_title)
            .setMessage(listOfNotNull(reason, getString(body)).joinToString("\n\n"))
            .setPositiveButton(keepLabel) { _, _ -> finalizeSaves(true) }
            .setNegativeButton(R.string.phantom_discard) { _, _ -> finalizeSaves(false) }
            .setNeutralButton(R.string.cancel) { _, _ -> finish() }
            .setCancelable(false).show()
    }

    private fun finalizeSaves(keep: Boolean) {
        val folder = directory ?: return
        val hasSeparatePeerSave = saves.hasSeparatePeerSave(folder)
        val peerSource = if (hasSeparatePeerSave) {
            runCatching { Uri.parse(File(folder, "peer-source").readText()) }.getOrNull()
        } else null
        val peerRomAccess = runCatching {
            Uri.parse(File(folder, "peer-rom-source").readText())
        }.getOrNull()
        lifecycleScope.launch {
            try {
                checkIdle()
                withContext(Dispatchers.IO) { saves.finish(folder, keep) }
                peerSource?.let(::releasePeerSavePermission)
                peerRomAccess?.takeIf { it != rom.uri }?.let(::releasePeerRomPermission)
                val resultMessage = when {
                    !keep -> R.string.phantom_discarded
                    hasSeparatePeerSave -> R.string.phantom_both_kept
                    else -> R.string.phantom_kept
                }
                Toast.makeText(this@PhantomActivity, resultMessage, Toast.LENGTH_SHORT).show()
                finish()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { fail(e.localizedMessage) }
        }
    }

    private fun fail(message: String?) {
        AlertDialog.Builder(this).setTitle(R.string.phantom_title).setMessage(message ?: getString(R.string.phantom_unavailable))
            .setPositiveButton(android.R.string.ok) { _, _ -> finish() }.setOnCancelListener { finish() }.show()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        players.indices.forEach { role ->
            stop(role)
            unbindPlayer(role)
        }
        stopService(Intent(this, PhantomCoordinatorService::class.java))
        super.onDestroy()
    }
}
