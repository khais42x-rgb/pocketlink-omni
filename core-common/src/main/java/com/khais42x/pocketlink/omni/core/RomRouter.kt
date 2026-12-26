package com.khais42x.pocketlink.omni.core

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Decides which core opens a file, from its extension.
 *
 * The table covers every core in the plan, including ones not built yet, so the
 * library can list DS and GameCube/Wii games before their cores land. Whether a
 * core is actually available is answered by [CoreRegistry].
 */
object RomRouter {
    private val table: Map<String, CoreId> = buildMap {
        listOf("gba", "agb", "gbc", "gb").forEach { put(it, CoreId.GBA) }
        listOf("nds", "ndz").forEach { put(it, CoreId.DS) }
        listOf("iso", "rvz", "gcz", "gcm", "wbfs", "wia", "ciso", "wad").forEach { put(it, CoreId.GC) }
    }

    /** Archive formats whose contents are checked to find the right core. */
    val archiveExtensions: Set<String> = setOf("zip", "7z")

    /** Soft-patch formats looked for next to a game file. */
    val patchExtensions: Set<String> = setOf("ips", "ups", "bps")

    fun extensionOf(fileName: String): String = fileName.substringAfterLast('.', "").lowercase()

    fun baseNameOf(fileName: String): String = fileName.substringBeforeLast('.', fileName)

    fun coreFor(extension: String): CoreId? = table[extension.lowercase()]

    fun isArchive(fileName: String): Boolean = extensionOf(fileName) in archiveExtensions

    /**
     * Looks at entries of a zip or 7z archive and returns the extension of the
     * first file that a core can open, or null. Reads entry headers only.
     */
    fun sniffZip(input: InputStream, maxEntries: Int = 100): String? {
        runCatching {
            ZipInputStream(input.buffered()).use { zip ->
                var count = 0
                while (count < maxEntries) {
                    val entry = zip.nextEntry ?: break
                    count++
                    if (!entry.isDirectory) {
                        val extension = extensionOf(entry.name.substringAfterLast('/'))
                        if (coreFor(extension) != null) return extension
                    }
                }
            }
        }
        return null
    }

    fun sniff7z(file: File, maxEntries: Int = 100): String? {
        return runCatching {
            SevenZFile.Builder().setFile(file).get().use { sevenZ ->
                var count = 0
                var entry = sevenZ.nextEntry
                while (entry != null && count < maxEntries) {
                    count++
                    if (!entry.isDirectory) {
                        val extension = extensionOf(entry.name.substringAfterLast('/'))
                        if (coreFor(extension) != null) return extension
                    }
                    entry = sevenZ.nextEntry
                }
            }
            null
        }.getOrNull()
    }
}
