package com.khais42x.pocketlink.omni.core

import android.content.Context
import android.net.Uri
import android.util.Log
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.FileInputStream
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
    private const val TAG = "RomRouter"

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
     * Looks at entries of a zip archive and returns the extension of the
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

    /**
     * Reads a .7z archive through ParcelFileDescriptor FileChannel without copying the archive.
     */
    fun sniff7z(context: Context, uri: Uri): String? {
        try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: run {
                Log.e(TAG, "openFileDescriptor returned null for 7z URI: $uri")
                return null
            }
            pfd.use { descriptor ->
                val fileStream = FileInputStream(descriptor.fileDescriptor)
                val runtime = Runtime.getRuntime()
                val availableHeapKb = ((runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()) - 32L * 1024 * 1024) / 1024).coerceAtLeast(16 * 1024)
                val maxMemoryLimitKb = availableHeapKb.coerceAtMost(256 * 1024).toInt()

                val sevenZFile = SevenZFile.builder()
                    .setMaxMemoryLimitKb(maxMemoryLimitKb)
                    .setSeekableByteChannel(fileStream.channel)
                    .get()
                sevenZFile.use { archive ->
                    var entry = archive.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val extension = extensionOf(entry.name.substringAfterLast('/'))
                            if (coreFor(extension) != null) return extension
                        }
                        entry = archive.nextEntry
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "7z Sniff Exception for $uri: ${e.javaClass.name}: ${e.message}", e)
        }
        return null
    }
}
