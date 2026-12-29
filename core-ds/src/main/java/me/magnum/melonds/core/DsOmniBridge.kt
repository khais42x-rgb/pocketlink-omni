package me.magnum.melonds.core

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import me.magnum.melonds.domain.repositories.RomsRepository
import me.magnum.melonds.impl.RomSaveFileManager
import me.magnum.melonds.multiplayer.MultiplayerNearby
import me.magnum.melonds.multiplayer.MultiplayerViewModel
import me.magnum.melonds.parcelables.RomParcelable
import me.magnum.melonds.ui.emulator.EmulatorActivity
import me.magnum.melonds.ui.romdetails.RomDetailsActivity
import me.magnum.melonds.multiplayer.phantom.PhantomActivity

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DsOmniBridgeEntryPoint {
    fun romsRepository(): RomsRepository
    fun romSaveFileManager(): RomSaveFileManager
}

object DsOmniBridge {
    private fun resolve(context: Context): DsOmniBridgeEntryPoint {
        return EntryPointAccessors.fromApplication(
            context.applicationContext,
            DsOmniBridgeEntryPoint::class.java,
        )
    }

    val nearbyRooms: StateFlow<List<MultiplayerViewModel.Nearby>>
        get() = MultiplayerNearby.rooms

    private var nearbyLease: Any? = null

    fun acquireNearby(context: Context) {
        if (nearbyLease == null) {
            nearbyLease = MultiplayerNearby.acquire(context, true)
        } else {
            MultiplayerNearby.resume(context)
        }
    }

    suspend fun pauseNearby() {
        MultiplayerNearby.pause()
    }

    fun releaseNearby() {
        nearbyLease?.let {
            MultiplayerNearby.release(it)
            nearbyLease = null
        }
    }

    suspend fun openRomDetails(context: Context, romUri: Uri) {
        val entryPoint = resolve(context)
        val rom = withContext(Dispatchers.IO) {
            entryPoint.romsRepository().getRomAtUri(romUri)
        }
        if (rom == null) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "ROM not in DS library — add its folder in DS Settings → ROMs", Toast.LENGTH_LONG).show()
            }
            return
        }
        val intent = Intent(context, RomDetailsActivity::class.java).apply {
            putExtra(RomDetailsActivity.KEY_ROM, RomParcelable(rom))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    suspend fun playWithClone(context: Context, romUri: Uri, trade: Boolean) {
        val entryPoint = resolve(context)
        val rom = withContext(Dispatchers.IO) {
            entryPoint.romsRepository().getRomAtUri(romUri)
        }
        if (rom == null) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "ROM not in DS library — add its folder in DS Settings → ROMs", Toast.LENGTH_LONG).show()
            }
            return
        }
        val intent = Intent(context, PhantomActivity::class.java).apply {
            putExtra(EmulatorActivity.KEY_ROM, RomParcelable(rom))
            if (trade) putExtra(PhantomActivity.EXTRA_TRADE_WITH_SECOND_SAVE, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    suspend fun shareSave(context: Context, romUri: Uri): Boolean {
        val entryPoint = resolve(context)
        val rom = withContext(Dispatchers.IO) {
            entryPoint.romsRepository().getRomAtUri(romUri)
        }
        if (rom == null) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "ROM not in DS library — add its folder in DS Settings → ROMs", Toast.LENGTH_LONG).show()
            }
            return false
        }
        val sharedSaveFile = withContext(Dispatchers.IO) {
            entryPoint.romSaveFileManager().prepareShareFile(rom)
        } ?: return false

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_STREAM, sharedSaveFile.uri)
            putExtra(Intent.EXTRA_TITLE, sharedSaveFile.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newUri(context.contentResolver, sharedSaveFile.fileName, sharedSaveFile.uri)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Save File").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(chooser) }.onFailure { return false }
        return true
    }

    suspend fun importSave(context: Context, romUri: Uri, sourceUri: Uri): Boolean {
        val entryPoint = resolve(context)
        val rom = withContext(Dispatchers.IO) {
            entryPoint.romsRepository().getRomAtUri(romUri)
        }
        if (rom == null) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "ROM not in DS library — add its folder in DS Settings → ROMs", Toast.LENGTH_LONG).show()
            }
            return false
        }
        val isPlausible = withContext(Dispatchers.IO) {
            entryPoint.romSaveFileManager().isPlausibleSaveFile(sourceUri)
        }
        if (!isPlausible) return false
        return withContext(Dispatchers.IO) {
            runCatching {
                entryPoint.romSaveFileManager().importSaveFile(rom, sourceUri)
            }.isSuccess
        }
    }
}
