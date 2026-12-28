package me.magnum.melonds.multiplayer

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.magnum.melonds.domain.model.RendererConfiguration
import org.json.JSONObject
import java.security.SecureRandom

object MultiplayerSession {
    private val operations = Mutex()
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    private var wakeLock: android.os.PowerManager.WakeLock? = null

    private val mutableActiveOnlineCode = MutableStateFlow<String?>(null)
    val activeOnlineCodeFlow: StateFlow<String?> = mutableActiveOnlineCode.asStateFlow()
    var activeOnlineCode: String?
        get() = mutableActiveOnlineCode.value
        private set(value) { mutableActiveOnlineCode.value = value }

    val active: Boolean get() = MultiplayerNative.active()

    private fun acquireLocks(context: Context) {
        val app = context.applicationContext
        try {
            if (wifiLock == null) {
                val wifiManager = app.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                val mode = if (android.os.Build.VERSION.SDK_INT >= 29) {
                    android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wifiManager?.createWifiLock(mode, "PocketLinkDS:LowLatencyWifiLock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
            if (wakeLock == null) {
                val powerManager = app.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                wakeLock = powerManager?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "PocketLinkDS:WakeLock")?.apply {
                    setReferenceCounted(false)
                    acquire(15 * 60 * 1000L)
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("MultiplayerSession", "Could not acquire low latency locks", e)
        }
    }

    private fun releaseLocks() {
        try {
            wifiLock?.let { if (it.isHeld) it.release() }
            wifiLock = null
            wakeLock?.let { if (it.isHeld) it.release() }
            wakeLock = null
        } catch (e: Exception) {
            android.util.Log.w("MultiplayerSession", "Could not release locks", e)
        }
    }

    fun configureRenderer(configuration: RendererConfiguration): RendererConfiguration {
        if (!active && me.magnum.melonds.multiplayer.phantom.PhantomPlayer.current == null) return configuration
        return configuration.copy(
            threadedRendering = true,
            conservativeCoverageEnabled = false,
        )
    }

    private fun mac(context: Context): ByteArray {
        val preferences = context.getSharedPreferences("watermelon_multiplayer", Context.MODE_PRIVATE)
        val stored = preferences.getString("mac", null)
        if (stored != null && stored.matches(Regex("[0-9a-f]{12}")))
            return stored.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val bytes = ByteArray(6).also { SecureRandom().nextBytes(it) }
        bytes[0] = ((bytes[0].toInt() or 2) and 0xfe).toByte()
        check(preferences.edit().putString("mac", bytes.joinToString("") { "%02x".format(it.toInt() and 255) }).commit())
        return bytes
    }

    suspend fun start(context: Context, name: String, maximum: Int = 16, code: String = "",
        guestRoute: MultiplayerDirectNetwork.Route? = null): Int = withContext(Dispatchers.IO) {
        operations.withLock {
            activeOnlineCode = null
            activeOnlineCode = null
            val player = name.trim().toByteArray(Charsets.UTF_8)
            require(player.isNotEmpty() && player.size <= 31)
            if (guestRoute != null) {
                val code = MultiplayerNative.start(2, player, guestRoute.owner.hostAddress.orEmpty().toByteArray(Charsets.UTF_8),
                    mac(context.applicationContext), maximum, guestRoute.local.address, guestRoute.interfaceIndex)
                if (code == 0) acquireLocks(context)
                return@withLock code
            }
            MultiplayerDirectNetwork.checkAvailable(context)
            val stopped = MultiplayerNative.stop()
            if (stopped != 0) return@withLock stopped
            try {
                MultiplayerDirectNetwork.stop()
                MultiplayerDirectNetwork.create(context, code)
                val route = checkNotNull(MultiplayerDirectNetwork.current).route
                val result = MultiplayerNative.start(1, player, byteArrayOf(), mac(context.applicationContext), maximum, route.local.address, route.interfaceIndex)
                if (result != 0) MultiplayerDirectNetwork.stop() else acquireLocks(context)
                result
            } catch (error: Throwable) {
                withContext(NonCancellable) { MultiplayerDirectNetwork.stop() }
                throw error
            }
        }
    }

    suspend fun startOnlineHost(context: Context, name: String, relayHostPort: String, roomCode: String, maximum: Int = 16): Int = withContext(Dispatchers.IO) {
        operations.withLock {
            activeOnlineCode = roomCode.uppercase()
            activeOnlineCode = roomCode.uppercase()
            val player = name.trim().toByteArray(Charsets.UTF_8)
            require(player.isNotEmpty() && player.size <= 31)
            val stopped = MultiplayerNative.stop()
            if (stopped != 0) return@withLock stopped
            val relayUrl = "relay://$relayHostPort/$roomCode"
            val code = MultiplayerNative.start(1, player, relayUrl.toByteArray(Charsets.UTF_8), mac(context.applicationContext), maximum, ByteArray(4), 0)
            if (code == 0) acquireLocks(context)
            return@withLock code
        }
    }

    suspend fun startOnlineGuest(context: Context, name: String, relayHostPort: String, roomCode: String, maximum: Int = 16): Int = withContext(Dispatchers.IO) {
        operations.withLock {
            activeOnlineCode = roomCode.uppercase()
            activeOnlineCode = roomCode.uppercase()
            val player = name.trim().toByteArray(Charsets.UTF_8)
            require(player.isNotEmpty() && player.size <= 31)
            val stopped = MultiplayerNative.stop()
            if (stopped != 0) return@withLock stopped
            val relayUrl = "relay://$relayHostPort/$roomCode"
            val code = MultiplayerNative.start(2, player, relayUrl.toByteArray(Charsets.UTF_8), mac(context.applicationContext), maximum, ByteArray(4), 0)
            if (code == 0) acquireLocks(context)
            return@withLock code
        }
    }

    suspend fun stop(): Int = withContext(Dispatchers.IO) {
        operations.withLock {
            activeOnlineCode = null
            activeOnlineCode = null
            releaseLocks()
            val result = MultiplayerNative.stop()
            if (result == 0) {
                try {
                    MultiplayerDirectNetwork.stop()
                } finally {
                    MultiplayerDirectNetwork.leave()
                }
            }
            result
        }
    }

    suspend fun status(): JSONObject = withContext(Dispatchers.IO) {
        JSONObject(String(MultiplayerNative.status(), Charsets.UTF_8)).also { result ->
            MultiplayerDirectNetwork.current?.let {
                result.put("direct_network", JSONObject().put("name", it.name).put("address", it.route.owner.hostAddress))
            }
        }
    }
}
