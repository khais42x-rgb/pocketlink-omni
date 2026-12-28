package com.khais42x.pocketlink.omni.core

import android.content.Context
import android.content.Intent
import android.net.Uri

/** The emulator cores PocketLink Omni knows about. */
enum class CoreId(val label: String, val process: String) {
    GBA("Game Boy / GBA", ":gba"),
    DS("Nintendo DS", ":ds"),
    GC("GameCube / Wii", ":gc"),
}

/** What a core can do, so the shell can show or hide features without knowing core internals. */
data class CoreCapabilities(
    val saveStates: Boolean = false,
    val rewind: Boolean = false,
    val cheats: Boolean = false,
    val localLink: Boolean = false,
    val onlineLink: Boolean = false,
)

/**
 * Everything the shell knows about the game the user picked.
 *
 * @param rom document URI of the game file (the app holds a persisted read grant for its folder).
 * @param displayName file name as shown by the document provider, e.g. "Pokemon Emerald.gba".
 * @param innerExtension for archives, the extension of the game file inside (e.g. "gba"); null otherwise.
 * @param patch optional soft-patch file with the same base name in the same folder (.ips/.ups/.bps).
 * @param patchName file name of [patch], so a core can check its format.
 */
data class LaunchRequest(
    val rom: Uri,
    val displayName: String,
    val innerExtension: String? = null,
    val patch: Uri? = null,
    val patchName: String? = null,
)

object MultiplayerMode {
    const val CREATE = "CREATE"
    const val JOIN = "JOIN"
    const val LOCAL = "LOCAL"
    const val REMOTE = "REMOTE"
    const val ONLINE = "ONLINE"
}

data class MultiplayerRequest(
    val rom: Uri,
    val displayName: String,
    val mode: String,
    val profileName: String? = null,
    val joinCode: String? = null,
    val host: String? = null,
    val port: Int? = null,
)

/**
 * Contract every core module implements. A core runs in its own Android process
 * ([CoreId.process]); the shell only ever talks to it through the Intent returned here,
 * so the shell never loads a core's native library.
 *
 * Implementations are registered in the core module's
 * `src/main/resources/META-INF/services/com.khais42x.pocketlink.omni.core.EmulatorCore`
 * and must have a public no-argument constructor.
 */
interface EmulatorCore {
    val id: CoreId

    /** Lower-case file extensions (without the dot) this core can open directly. */
    val extensions: Set<String>

    val capabilities: CoreCapabilities

    /** Intent that starts this core on [request]. */
    fun launchIntent(context: Context, request: LaunchRequest): Intent

    fun settingsIntent(context: Context): Intent? = null

    fun multiplayerIntent(context: Context, request: MultiplayerRequest): Intent? = null

    fun romConfigIntent(context: Context, request: LaunchRequest): Intent? = null
}
