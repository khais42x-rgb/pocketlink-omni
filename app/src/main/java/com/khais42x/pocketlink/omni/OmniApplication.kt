package com.khais42x.pocketlink.omni

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.system.Os
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import me.magnum.melonds.MelonDSAndroidInterface
import me.magnum.melonds.NativeCoreLoader
import me.magnum.melonds.R
import me.magnum.melonds.common.UriFileHandler
import me.magnum.melonds.common.uridelegates.UriHandler
import me.magnum.melonds.domain.repositories.SettingsRepository
import me.magnum.melonds.impl.AppLogFileRecorder
import me.magnum.melonds.impl.SettingsBackupManager
import me.magnum.melonds.impl.retroachievements.offline.HardcoreOfflineLossTracker
import me.magnum.melonds.migrations.Migrator
import java.io.File
import javax.inject.Inject

/**
 * The single Application class for the whole APK. Android creates it in every process
 * (shell, ":gba", ":ds", ":phantom_primary", ":phantom_peer", and later ":gc"), so start-up work is split by process:
 * a core's set-up must only run in that core's process.
 */
@HiltAndroidApp
class OmniApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var migrator: Migrator
    @Inject lateinit var uriHandler: UriHandler
    @Inject lateinit var hardcoreOfflineLossTracker: HardcoreOfflineLossTracker
    @Inject lateinit var settingsBackupManager: SettingsBackupManager
    @Inject lateinit var appLogFileRecorder: AppLogFileRecorder

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val processName = currentProcessName(base)
        if (processName.endsWith(":ds") || processName.endsWith(":phantom_primary") || processName.endsWith(":phantom_peer")) {
            if (me.magnum.melonds.ui.settings.RestartAppActivity.isRestartProcess(base)) return
            me.magnum.melonds.impl.FreedrenoSettings.applyAtStartup(base)
            NativeCoreLoader.load()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val processName = currentProcessName(this)
        val process = OmniProcess.from(processName)
        Log.i(TAG, "start process=$process ($processName)")

        if (processName.endsWith(":phantom_primary") || processName.endsWith(":phantom_peer")) {
            MelonDSAndroidInterface.setup(
                UriFileHandler(this, uriHandler),
                settingsRepository.getVulkanDriverConfiguration(applicationInfo.nativeLibraryDir),
            )
            return
        }

        if (process == OmniProcess.DS) {
            if (me.magnum.melonds.ui.settings.RestartAppActivity.isRestartProcess(this)) return
            giveLibrashaderACacheDirectory()
            createNotificationChannels()
            applyTheme()
            performMigrations()
            settingsBackupManager.initializeMirror()
            appLogFileRecorder.start()
            recoverUnexpectedHardcoreOfflineLossIfNeeded()
            MelonDSAndroidInterface.setup(
                UriFileHandler(this, uriHandler),
                settingsRepository.getVulkanDriverConfiguration(applicationInfo.nativeLibraryDir),
            )
        }
    }

    private fun giveLibrashaderACacheDirectory() {
        runCatching {
            Os.setenv("HOME", filesDir.absolutePath, false)
            Os.setenv("XDG_CACHE_HOME", File(filesDir, "cache").absolutePath, false)
        }.onFailure {
            Log.w(TAG, "Could not point librashader at a cache directory", it)
        }
    }

    private fun createNotificationChannels() {
        val defaultChannel = NotificationChannelCompat.Builder(
            NOTIFICATION_CHANNEL_ID_BACKGROUND_TASKS,
            NotificationManagerCompat.IMPORTANCE_LOW,
        )
            .setName(getString(R.string.notification_channel_background_tasks))
            .build()

        val notificationManager = NotificationManagerCompat.from(this)
        notificationManager.createNotificationChannel(defaultChannel)
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun applyTheme() {
        GlobalScope.launch(Dispatchers.Main) {
            settingsRepository.observeTheme().collect {
                AppCompatDelegate.setDefaultNightMode(it.nightMode)
            }
        }
    }

    private fun performMigrations() {
        migrator.performMigrations()
    }

    private fun recoverUnexpectedHardcoreOfflineLossIfNeeded() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val pendingLoss = hardcoreOfflineLossTracker.consumePendingUnlocks() ?: return
        if (pendingLoss.totalCount <= 0) return

        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID_BACKGROUND_TASKS)
            .setSmallIcon(R.drawable.ic_melon_small)
            .setContentTitle(getString(R.string.offline_ra_hardcore_loss_notification_title))
            .setContentText(
                getString(
                    R.string.ra_pending_process_loss_notification_message,
                    pendingLoss.totalCount,
                    pendingLoss.achievementCount,
                    pendingLoss.leaderboardCount,
                    pendingLoss.gameTitle,
                ),
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(this).notify(
                NOTIFICATION_ID_HARDCORE_OFFLINE_LOSS,
                notification,
            )
        } catch (_: SecurityException) {
            hardcoreOfflineLossTracker.markPendingSubmissions(
                userId = pendingLoss.userId,
                contentId = pendingLoss.contentId,
                gameTitle = pendingLoss.gameTitle,
                achievementCount = pendingLoss.achievementCount,
                leaderboardCount = pendingLoss.leaderboardCount,
            )
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .apply {
                if (::workerFactory.isInitialized) {
                    setWorkerFactory(workerFactory)
                }
            }
            .build()

    private fun currentProcessName(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            runCatching { File("/proc/self/cmdline").readText().trimEnd('\u0000') }.getOrDefault(context.packageName)
        }

    private companion object {
        const val TAG = "PocketLinkOmni"
        const val NOTIFICATION_CHANNEL_ID_BACKGROUND_TASKS = "channel_cheat_importing"
        const val NOTIFICATION_ID_HARDCORE_OFFLINE_LOSS = 2002
    }
}

enum class OmniProcess {
    SHELL, GBA, DS, GC, OTHER;

    companion object {
        fun from(processName: String): OmniProcess = when {
            !processName.contains(':') -> SHELL
            processName.endsWith(":gba") -> GBA
            processName.endsWith(":ds") -> DS
            processName.endsWith(":phantom_primary") -> DS
            processName.endsWith(":phantom_peer") -> DS
            processName.endsWith(":gc") -> GC
            else -> OTHER
        }
    }
}
