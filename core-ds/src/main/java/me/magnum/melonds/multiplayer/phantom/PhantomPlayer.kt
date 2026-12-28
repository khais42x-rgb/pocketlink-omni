package me.magnum.melonds.multiplayer.phantom

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.magnum.melonds.MelonEmulator
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.ConsoleType
import me.magnum.melonds.domain.model.EmulatorConfiguration
import me.magnum.melonds.multiplayer.MultiplayerNative
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.util.UUID

class PhantomPlayer(private val activity: Activity, val primary: Boolean) {
    companion object {
        @Volatile var current: PhantomPlayer? = null
            internal set

        const val ATTACH = 1
        const val READY = 2
        const val SWITCH = 3
        const val CLOSE = 4
        const val CLOSED = 5
        const val ERROR = 6
        const val FAST_FORWARD = 7
        const val SESSION = "phantom_session"
        const val OWNER = "phantom_owner"
    }

    private val id = UUID.fromString(activity.intent.getStringExtra(SESSION))
    private val coordinator = activity.intent.extras?.getBinder(OWNER)?.let(::Messenger)
    val folder = File(File(File(activity.noBackupFilesDir, "phantom"), id.toString()), if (primary) "primary" else "peer")
    private val mutex = Mutex()
    private var lease: RandomAccessFile? = null
    private val main = Handler(Looper.getMainLooper())
    private val attached = CompletableDeferred<Unit>()
    private var bound = false
    private val ownerConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (service != coordinator?.binder || !service.isBinderAlive) {
                disconnected()
                return
            }
            notify(ATTACH)
            attached.complete(Unit)
        }

        override fun onServiceDisconnected(name: ComponentName) = disconnected()
        override fun onBindingDied(name: ComponentName) = disconnected()
        override fun onNullBinding(name: ComponentName) = disconnected()
    }
    private val endpoint = Messenger(Handler(Looper.getMainLooper()) { msg ->
        when (msg.what) {
            CLOSE -> activity.finishAndRemoveTask()
            FAST_FORWARD -> {
                val enabled = msg.data.getBoolean("enabled")
                (activity as? me.magnum.melonds.ui.emulator.EmulatorActivity)?.applyPhantomFastForward(enabled)
            }
        }
        true
    })
    val save: Uri get() = Uri.fromFile(File(folder, "game.sav"))

    fun notify(what: Int, detail: String? = null, enabled: Boolean? = null) {
        val msg = Message.obtain(null, what, if (primary) 0 else 1, activity.taskId)
        msg.data = Bundle().apply {
            putString(SESSION, id.toString())
            putString("detail", detail)
            enabled?.let { putBoolean("enabled", it) }
        }
        msg.replyTo = endpoint
        try {
            coordinator?.send(msg)
        } catch (_: RemoteException) {
            main.post { activity.finish() }
        }
    }

    fun attach() {
        try {
            val service = Intent(activity, PhantomCoordinatorService::class.java).setAction(id.toString())
            service.putExtras(Bundle().apply { putBinder(OWNER, checkNotNull(coordinator).binder) })
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                activity.applicationContext.startForegroundService(service)
            } else {
                activity.applicationContext.startService(service)
            }
            bound = activity.applicationContext.bindService(service, ownerConnection, Context.BIND_AUTO_CREATE)
            if (!bound) disconnected()
        } catch (_: Exception) {
            disconnected()
        }
    }

    private fun disconnected() {
        attached.cancel()
        activity.finish()
    }

    private fun getEnetIdentity(): ByteArray {
        val identity = ByteArray(6)
        identity[0] = 2
        identity[1] = 2
        identity[2] = 3
        identity[3] = 4
        identity[4] = 5
        identity[5] = if (primary) 1.toByte() else 2.toByte()
        return identity
    }

    suspend fun connect() = withContext(Dispatchers.IO) {
        attached.await()
        mutex.withLock {
            check(coordinator?.binder?.isBinderAlive == true && File(folder, "game.sav").isFile)
            val lock = RandomAccessFile(File(folder, "owner"), "rw")
            try {
                check(lock.channel.tryLock() != null) { activity.getString(R.string.phantom_busy) }
                val address = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
                val index = 0
                val identity = getEnetIdentity()
                val name = if (primary) "Principal" else "Phantom"
                val bindAddr = byteArrayOf(0, 0, 0, 0)
                val code = MultiplayerNative.start(if (primary) 1 else 2, name.toByteArray(),
                    address.hostAddress.orEmpty().toByteArray(), identity, 2, bindAddr, index)
                check(code == 0) { activity.getString(R.string.phantom_link_error, code) }
                MultiplayerNative.setLocalFastForwardAllowed(true)
                lease = lock
                notify(READY)
            } catch (e: Throwable) {
                lock.close()
                throw e
            }
        }
    }

    fun configuration(config: EmulatorConfiguration): EmulatorConfiguration {
        check(config.consoleType == ConsoleType.DS)

        return config.copy(
            internalDirectory = folder.absolutePath,
            dsFirmwareUri = if (config.useCustomBios) Uri.fromFile(File(folder, "firmware.bin")) else config.dsFirmwareUri,
            wfcSettingsPath = File(folder, "wfcsettings.bin").absolutePath,
            firmwareConfiguration = config.firmwareConfiguration.copy(
                randomizeMacAddress = !primary,
                internalMacAddress = null
            )
        )
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                MelonEmulator.pauseEmulation()
                MelonEmulator.stopEmulation()
                check(MultiplayerNative.stop() == 0)
                notify(CLOSED)
            } finally {
                try {
                    if (bound) activity.applicationContext.unbindService(ownerConnection)
                } finally {
                    android.os.Process.killProcess(android.os.Process.myPid())
                }
            }
        }
    }
}
