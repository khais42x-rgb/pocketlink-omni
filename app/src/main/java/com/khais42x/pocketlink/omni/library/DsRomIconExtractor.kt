package com.khais42x.pocketlink.omni.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.LruCache
import androidx.core.graphics.createBitmap
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.zip.ZipInputStream
import kotlin.math.min

object DsRomIconExtractor {
    private const val ICON_CACHE_DIR = "rom_icons"
    private const val MAX_MEMORY_CACHE_BYTES = 16 * 1024 * 1024

    private val memoryCache = object : LruCache<String, Bitmap>(MAX_MEMORY_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    fun getRomIcon(context: Context, uri: Uri): Bitmap? {
        val hash = uri.toString().hashCode().toString()
        val memoryBmp = memoryCache.get(hash)
        if (memoryBmp != null) return memoryBmp

        // Check disk cache
        val cacheDir = File(context.cacheDir, ICON_CACHE_DIR)
        val diskFile = File(cacheDir, "$hash.png")
        if (diskFile.isFile) {
            val diskBmp = BitmapFactory.decodeFile(diskFile.absolutePath)
            if (diskBmp != null) {
                memoryCache.put(hash, diskBmp)
                return diskBmp
            }
        }

        // Delete any leftover legacy scan_temp files
        runCatching {
            context.cacheDir.listFiles()?.filter { it.name.startsWith("scan_temp_") }?.forEach { it.delete() }
        }

        val bitmap = extractFromUri(context, uri)
        if (bitmap != null) {
            memoryCache.put(hash, bitmap)
            if (cacheDir.isDirectory || cacheDir.mkdirs()) {
                try {
                    diskFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                } catch (_: Exception) {}
            }
        }
        return bitmap
    }

    private fun extractFromUri(context: Context, uri: Uri): Bitmap? {
        val name = uri.lastPathSegment ?: uri.toString()
        val ext = name.substringAfterLast('.', "").lowercase()

        return if (ext == "7z") {
            try {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
                pfd.use { descriptor ->
                    val fileStream = FileInputStream(descriptor.fileDescriptor)
                    val sevenZFile = SevenZFile.builder()
                        .setMaxMemoryLimitKb(calculateMaxMemoryLimitKb())
                        .setSeekableByteChannel(fileStream.channel)
                        .get()
                    sevenZFile.use { archive ->
                        var iconBitmap: Bitmap? = null
                        var entry = archive.nextEntry
                        while (entry != null) {
                            val innerExt = entry.name.substringAfterLast('.', "").lowercase()
                            if (!entry.isDirectory && (innerExt == "nds" || innerExt == "ndz")) {
                                iconBitmap = extractIcon(archive.getInputStream(entry))
                                break
                            }
                            entry = archive.nextEntry
                        }
                        iconBitmap
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("DsRomIconExtractor", "7z icon extraction error for $uri: ${e.javaClass.name}: ${e.message}", e)
                null
            }
        } else {
            try {
                context.contentResolver.openInputStream(uri)?.use { rawStream ->
                    val buffered = BufferedInputStream(rawStream, 8192)
                    buffered.mark(8)
                    val magic = ByteArray(4)
                    val readMagic = buffered.read(magic, 0, 4)
                    buffered.reset()

                    if (readMagic == 4 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte() && magic[2] == 0x03.toByte() && magic[3] == 0x04.toByte()) {
                        val zipStream = ZipInputStream(buffered)
                        var iconBitmap: Bitmap? = null
                        while (true) {
                            val entry = zipStream.nextEntry ?: break
                            val innerExt = entry.name.substringAfterLast('.', "").lowercase()
                            if (!entry.isDirectory && (innerExt == "nds" || innerExt == "ndz")) {
                                iconBitmap = extractIcon(BufferedInputStream(zipStream, 8192))
                                break
                            }
                        }
                        iconBitmap
                    } else {
                        extractIcon(buffered)
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun calculateMaxMemoryLimitKb(): Int {
        val runtime = Runtime.getRuntime()
        val maxHeapBytes = runtime.maxMemory()
        val usedHeapBytes = runtime.totalMemory() - runtime.freeMemory()
        val availableHeapKb = ((maxHeapBytes - usedHeapBytes - 32L * 1024 * 1024) / 1024).coerceAtLeast(16 * 1024)
        return availableHeapKb.coerceAtMost(256 * 1024).toInt()
    }

    private fun extractIcon(inputStream: InputStream): Bitmap? {
        val header = ByteArray(0x70)
        var readBytes = 0
        while (readBytes < header.size) {
            val count = inputStream.read(header, readBytes, header.size - readBytes)
            if (count < 0) break
            readBytes += count
        }
        if (readBytes < 0x6C) return null

        val bannerOffset = (header[0x68].toInt() and 0xFF) or
                ((header[0x69].toInt() and 0xFF) shl 8) or
                ((header[0x6A].toInt() and 0xFF) shl 16) or
                ((header[0x6B].toInt() and 0xFF) shl 24)

        if (bannerOffset <= 0) return null

        skipStreamBytes(inputStream, bannerOffset.toLong() + 32L - 0x70L)

        val tileData = ByteArray(512)
        var tileRead = 0
        while (tileRead < tileData.size) {
            val count = inputStream.read(tileData, tileRead, tileData.size - tileRead)
            if (count < 0) break
            tileRead += count
        }
        if (tileRead < 512) return null

        val paletteData = ByteArray(32)
        var palRead = 0
        while (palRead < paletteData.size) {
            val count = inputStream.read(paletteData, palRead, paletteData.size - palRead)
            if (count < 0) break
            palRead += count
        }
        if (palRead < 32) return null

        val argbPalette = IntArray(16)
        for (i in 0 until 16) {
            val lower = paletteData[i * 2].toInt() and 0xFF
            val upper = paletteData[(i * 2) + 1].toInt() and 0xFF
            val val16 = (upper shl 8) or lower

            val red = (val16 and 0x1F) * 255 / 31
            val green = ((val16 shr 5) and 0x1F) * 255 / 31
            val blue = ((val16 shr 10) and 0x1F) * 255 / 31
            argbPalette[i] = Color.argb(if (i == 0) 0 else 255, red, green, blue)
        }

        val pixels = IntArray(32 * 32)
        for (ty in 0 until 4) {
            for (tx in 0 until 4) {
                for (i in 0 until 32) {
                    val data = tileData[(ty * 4 + tx) * 32 + i]
                    val first = ((data.toInt() and 0xF0) ushr 4) and 0x0F
                    val second = data.toInt() and 0x0F

                    val outputX = tx * 8 + (i % 4) * 2
                    val outputY = ty * 8 + i / 4
                    val finalPos = outputY * 32 + outputX

                    pixels[finalPos] = if (second == 0) 0 else argbPalette[second]
                    pixels[finalPos + 1] = if (first == 0) 0 else argbPalette[first]
                }
            }
        }

        val bitmap = createBitmap(32, 32)
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(pixelsToByteArray(pixels)))
        return bitmap
    }

    private fun skipStreamBytes(inputStream: InputStream, bytes: Long) {
        if (bytes <= 0) return
        val buffer = ByteArray(1024)
        var remaining = bytes
        do {
            val toRead = min(remaining, buffer.size.toLong()).toInt()
            val read = inputStream.read(buffer, 0, toRead)
            if (read <= 0) break
            remaining -= read
        } while (remaining > 0)
    }

    private fun pixelsToByteArray(pixels: IntArray): ByteArray {
        val buffer = ByteBuffer.allocate(pixels.size * 4)
        for (pixel in pixels) {
            buffer.put((pixel ushr 16 and 0xFF).toByte()) // R
            buffer.put((pixel ushr 8 and 0xFF).toByte())  // G
            buffer.put((pixel and 0xFF).toByte())         // B
            buffer.put((pixel ushr 24 and 0xFF).toByte()) // A
        }
        return buffer.array()
    }
}
