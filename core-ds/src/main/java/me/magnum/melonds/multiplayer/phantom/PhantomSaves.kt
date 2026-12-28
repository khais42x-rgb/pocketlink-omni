package me.magnum.melonds.multiplayer.phantom

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import me.magnum.melonds.R
import me.magnum.melonds.common.romprocessors.RomFileProcessorFactory
import me.magnum.melonds.domain.model.ConsoleType
import me.magnum.melonds.domain.model.EmulatorConfiguration
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.model.rom.config.RomGbaSlotConfig
import me.magnum.melonds.domain.model.rom.config.RuntimeConsoleType
import me.magnum.melonds.domain.repositories.SettingsRepository
import me.magnum.melonds.impl.RomSaveFileManager
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject

/** Prepares isolated in-game saves for the two emulated players and verifies any save we publish. */
class PhantomSaves @Inject constructor(
    @ApplicationContext private val context: Context,
    private val saves: RomSaveFileManager,
    private val settings: SettingsRepository,
    private val romFileProcessorFactory: RomFileProcessorFactory,
) {
    private val root get() = File(context.noBackupFilesDir, "phantom")

    fun pending(rom: Rom): File? = root.listFiles()?.singleOrNull {
        val origin = File(it, "rom")
        origin.isFile && origin.readText() == rom.uri.toString()
    }

    fun hasSeparatePeerSave(directory: File): Boolean = File(directory, "peer-source").isFile

    private fun isSupportedDsRom(rom: Rom, config: EmulatorConfiguration): Boolean =
        !rom.isDsiWareTitle && rom.config.runtimeConsoleType != RuntimeConsoleType.DSi &&
            config.consoleType == ConsoleType.DS && !config.dldiSdCardConfiguration.enabled &&
            rom.config.gbaSlotConfig !is RomGbaSlotConfig.GbaRom

    suspend fun prepare(
        rom: Rom,
        peerSource: Uri? = null,
        peerRom: Rom = rom,
        peerRomAccessUri: Uri? = null,
    ): File {
        val config = settings.getEmulatorConfiguration(rom.config, rom.resolvedDsiProfile)
        val peerConfig = settings.getEmulatorConfiguration(peerRom.config, peerRom.resolvedDsiProfile)
        require(isSupportedDsRom(rom, config) && isSupportedDsRom(peerRom, peerConfig)) {
            context.getString(R.string.phantom_ds_only)
        }
        val source = saves.findExistingSaveFile(rom)?.uri
            ?: error(context.getString(R.string.rom_save_file_missing))
        require(saves.isPlausibleSaveFile(source)) { context.getString(R.string.rom_save_file_missing) }
        if (peerSource != null) {
            require(peerSource.toString() != source.toString()) { context.getString(R.string.phantom_peer_same) }
            require(saves.isPlausibleSaveFile(peerSource)) { context.getString(R.string.phantom_peer_invalid) }
        }

        val primaryRom = resolveRomFile(rom)
        val peerRomFile = if (peerRom.uri == rom.uri) primaryRom else resolveRomFile(peerRom)

        val directory = File(root, UUID.randomUUID().toString())
        check(directory.mkdirs())
        try {
            val backup = File(directory, "original.sav")
            copyToFile(source, backup)
            check(backup.length() > 0 && matches(source, backup)) { context.getString(R.string.phantom_conflict) }

            val peerBackup = File(directory, "peer-original.sav")
            if (peerSource != null) {
                copyToFile(peerSource, peerBackup)
                check(peerBackup.length() > 0 && matches(peerSource, peerBackup)) {
                    context.getString(R.string.phantom_conflict)
                }
                File(directory, "peer-source").writeText(peerSource.toString())
                peerRomAccessUri?.let { File(directory, "peer-rom-source").writeText(it.toString()) }
            }

            File(directory, "source").writeText(source.toString())
            for ((role, playerConfig) in listOf("primary" to config, "peer" to peerConfig)) {
                val player = File(directory, role)
                check(player.mkdir())
                val playerBackup = if (role == "peer" && peerSource != null) peerBackup else backup
                playerBackup.copyTo(File(player, "game.sav"))

                val resolvedRomFile = if (role == "primary") primaryRom else peerRomFile
                val localRomFile = File(player, "rom.nds")
                context.contentResolver.openInputStream(resolvedRomFile)?.use { input ->
                    localRomFile.outputStream().use { output ->
                        input.copyTo(output)
                        output.fd.sync()
                    }
                } ?: error("Could not open the resolved ROM file")
                check(localRomFile.length() > 0) { "The resolved ROM file is empty" }

                if (playerConfig.useCustomBios) {
                    val firmware = checkNotNull(playerConfig.dsFirmwareUri)
                    saves.openInputStream(firmware).use { input ->
                        File(player, "firmware.bin").outputStream().use { input.copyTo(it) }
                    }
                }
                val localWfc = File(playerConfig.internalDirectory, "wfcsettings.bin")
                val wfc = playerConfig.wfcSettingsPath?.let(Uri::parse)
                    ?: localWfc.takeIf { it.isFile }?.let(Uri::fromFile)
                val playerWfc = File(player, "wfcsettings.bin")
                if (wfc != null) {
                    saves.openInputStream(wfc).use { input ->
                        playerWfc.outputStream().use { input.copyTo(it) }
                    }
                } else {
                    check(playerWfc.createNewFile()) { "Could not create the player WFC settings file" }
                }
            }
            File(directory, "rom").writeText(rom.uri.toString())
            return directory
        } catch (e: Throwable) {
            directory.deleteRecursively()
            throw e
        }
    }

    fun finish(directory: File, keep: Boolean) {
        RandomAccessFile(File(directory, "primary/owner"), "rw").use { primary ->
            primary.channel.tryLock().use { mainLock ->
                check(mainLock != null) { context.getString(R.string.phantom_busy) }
                RandomAccessFile(File(directory, "peer/owner"), "rw").use { peer ->
                    peer.channel.tryLock().use { peerLock ->
                        check(peerLock != null) { context.getString(R.string.phantom_busy) }

                        val source = Uri.parse(File(directory, "source").readText())
                        publishResult(
                            source = source,
                            original = File(directory, "original.sav"),
                            result = File(directory, "primary/game.sav"),
                            publishing = File(directory, "publishing"),
                            keep = keep,
                        )

                        val peerSourceFile = File(directory, "peer-source")
                        if (peerSourceFile.isFile) {
                            publishResult(
                                source = Uri.parse(peerSourceFile.readText()),
                                original = File(directory, "peer-original.sav"),
                                result = File(directory, "peer/game.sav"),
                                publishing = File(directory, "publishing-peer"),
                                keep = keep,
                            )
                        }
                        check(directory.deleteRecursively())
                    }
                }
            }
        }
    }

    private fun publishResult(
        source: Uri,
        original: File,
        result: File,
        publishing: File,
        keep: Boolean,
    ) {
        if (!keep && !publishing.exists()) return
        val target = if (keep) result else original
        require(target.length() > 0)
        if (matches(source, target)) return

        check(matches(source, original) || (publishing.exists() && wasInterrupted(source, result, original))) {
            context.getString(R.string.phantom_conflict)
        }
        publishing.outputStream().use { it.fd.sync() }
        target.inputStream().use { input -> saves.openOutputStream(source).use { input.copyTo(it) } }
        check(matches(source, target)) { context.getString(R.string.phantom_save_failed) }
    }

    private suspend fun resolveRomFile(rom: Rom): Uri {
        val document = DocumentFile.fromSingleUri(context, rom.uri)
            ?: error("Could not access ${rom.name}")
        val processor = romFileProcessorFactory.getFileRomProcessorForDocument(document)
            ?: error("Unsupported ROM format for ${rom.name}")
        return processor.getRealRomUri(rom)
            ?: error("Could not extract the ROM data for ${rom.name}")
    }

    private fun copyToFile(source: Uri, target: File) {
        saves.openInputStream(source).use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
                output.fd.sync()
            }
        }
    }

    private fun matches(uri: Uri, file: File): Boolean {
        val saved = saves.openInputStream(uri).use(::digest)
        return file.inputStream().use(::digest).contentEquals(saved)
    }

    private fun digest(input: InputStream): ByteArray {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            hash.update(buffer, 0, count)
        }
        return hash.digest()
    }

    private fun wasInterrupted(source: Uri, result: File, original: File): Boolean {
        fun prefixOf(file: File): Boolean = saves.openInputStream(source).buffered().use { current ->
            file.inputStream().buffered().use { expected ->
                var next = current.read()
                while (next >= 0) {
                    if (expected.read() != next) return false
                    next = current.read()
                }
                true
            }
        }
        return prefixOf(result) || prefixOf(original)
    }
}
