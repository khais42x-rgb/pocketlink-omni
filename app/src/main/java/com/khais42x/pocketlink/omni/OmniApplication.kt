package com.khais42x.pocketlink.omni

import android.app.Application
import android.os.Build
import android.util.Log
import java.io.File

/**
 * The single Application class for the whole APK. Android creates it in every process
 * (shell, ":gba", and later ":ds" and ":gc"), so start-up work is split by process:
 * a core's set-up must only run in that core's process.
 */
class OmniApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        val process = OmniProcess.from(currentProcessName())
        Log.i(TAG, "start process=$process")
        when (process) {
            OmniProcess.SHELL -> Unit // the library screen loads lazily
            OmniProcess.GBA -> Unit // aGBA initialises lazily through AgbaApp.get()
            OmniProcess.DS -> Unit // Phase 3: PocketLink DS start-up (Hilt, Room, WorkManager)
            OmniProcess.GC -> Unit // Phase 4: Dolphin start-up
            OmniProcess.OTHER -> Unit
        }
    }

    private fun currentProcessName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            runCatching { File("/proc/self/cmdline").readText().trimEnd('\u0000') }.getOrDefault(packageName)
        }

    private companion object {
        const val TAG = "PocketLinkOmni"
    }
}

enum class OmniProcess {
    SHELL, GBA, DS, GC, OTHER;

    companion object {
        fun from(processName: String): OmniProcess = when {
            !processName.contains(':') -> SHELL
            processName.endsWith(":gba") -> GBA
            processName.endsWith(":ds") -> DS
            processName.endsWith(":gc") -> GC
            else -> OTHER
        }
    }
}
