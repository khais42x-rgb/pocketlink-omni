package me.magnum.melonds.impl.emulator

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import me.magnum.melonds.common.uridelegates.UriHandler
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.repositories.SettingsRepository
import me.magnum.melonds.extensions.findChildUri

class SramProvider(
    private val settingsRepository: SettingsRepository,
    private val uriHandler: UriHandler,
    private val contentResolver: ContentResolver,
) {

    @Throws(SramLoadException::class)
    fun getSramForRom(rom: Rom): Uri {
        val rootDirUri = settingsRepository.getSaveFileDirectory(rom)

        val rootDocument = uriHandler.getUriTreeDocument(rootDirUri) ?: throw SramLoadException("Cannot create root document: $rootDirUri")
        val romDocument = uriHandler.getUriDocument(rom.uri)

        val romFileName = romDocument?.name ?: throw SramLoadException("Cannot determine SRAM file name: ${romDocument?.uri}")
        val saveExtension = if (settingsRepository.useSrmExtensionForSaveFiles()) "srm" else "sav"
        val sramFileName = romFileName.replaceAfterLast('.', saveExtension, "$romFileName.$saveExtension")
        Log.i("SramProvider", "resolved save file '$sramFileName' for rom='${rom.name}'")

        val existingSramUri = rootDocument.findChildUri(contentResolver, sramFileName)
        if (existingSramUri != null) {
            return existingSramUri
        }

        // First launch: check if an existing save file exists in the ROM's folder and copy it into Omni's internal save folder.
        val copiedSramUri = copyExistingExternalSaveIfAvailable(rom, romFileName, rootDocument, sramFileName)
        if (copiedSramUri != null) {
            return copiedSramUri
        }

        val newSramUri = rootDocument.createFile("application/*", sramFileName)?.uri
        return if (newSramUri == null) {
            rootDocument.findChildUri(contentResolver, sramFileName) ?: throw SramLoadException("Could not create temporary SRAM file at ${rootDocument.uri}")
        } else {
            newSramUri
        }
    }

    private fun copyExistingExternalSaveIfAvailable(
        rom: Rom,
        romFileName: String,
        targetRootDocument: androidx.documentfile.provider.DocumentFile,
        targetSramFileName: String,
    ): Uri? {
        val parentUri = rom.parentTreeUri ?: return null
        val parentDocument = uriHandler.getUriTreeDocument(parentUri) ?: return null

        val savName = romFileName.replaceAfterLast('.', "sav", "$romFileName.sav")
        val srmName = romFileName.replaceAfterLast('.', "srm", "$romFileName.srm")

        val sourceDoc = parentDocument.findFile(savName) ?: parentDocument.findFile(srmName) ?: return null
        val sourceUri = sourceDoc.uri

        return try {
            val targetDoc = targetRootDocument.createFile("application/*", targetSramFileName) ?: return null
            contentResolver.openInputStream(sourceUri)?.use { input ->
                contentResolver.openOutputStream(targetDoc.uri, "wt")?.use { output ->
                    input.copyTo(output)
                }
            }
            Log.i("SramProvider", "First launch: successfully copied existing save from $sourceUri to ${targetDoc.uri}")
            targetDoc.uri
        } catch (e: Throwable) {
            Log.w("SramProvider", "Could not copy existing external save file from $sourceUri", e)
            null
        }
    }
}
