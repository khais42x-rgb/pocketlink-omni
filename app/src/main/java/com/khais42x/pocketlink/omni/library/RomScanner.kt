package com.khais42x.pocketlink.omni.library

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.RomRouter
import java.io.File
import java.io.FileInputStream

/** A game file found in one of the user's ROM folders. */
data class RomEntry(
    val uri: Uri,
    val name: String,
    val core: CoreId,
    val innerExtension: String?,
    val patch: Uri?,
    val patchName: String?,
) {
    val title: String get() = RomRouter.baseNameOf(name)
}

/** Walks a folder the user picked (Storage Access Framework tree) and finds games for every core. */
class RomScanner(private val context: Context) {

    private class Child(val documentId: String, val name: String, val isDirectory: Boolean)

    fun scan(tree: Uri): List<RomEntry> {
        val found = ArrayList<RomEntry>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.addLast(DocumentsContract.getTreeDocumentId(tree) to 0)
        while (queue.isNotEmpty()) {
            val (parentId, depth) = queue.removeFirst()
            val children = children(tree, parentId)
            val patches = children
                .filter { !it.isDirectory && RomRouter.extensionOf(it.name) in RomRouter.patchExtensions }
                .associateBy { RomRouter.baseNameOf(it.name).lowercase() }
            for (child in children) {
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (depth < MAX_DEPTH) queue.addLast(child.documentId to depth + 1)
                    continue
                }
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, child.documentId)
                val (core, innerExtension) = route(child.name, uri) ?: continue
                val patch = patches[RomRouter.baseNameOf(child.name).lowercase()]
                found += RomEntry(
                    uri = uri,
                    name = child.name,
                    core = core,
                    innerExtension = innerExtension,
                    patch = patch?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it.documentId) },
                    patchName = patch?.name,
                )
            }
        }
        return found
    }

    private fun route(name: String, uri: Uri): Pair<CoreId, String?>? {
        val ext = RomRouter.extensionOf(name)
        if (RomRouter.isArchive(name)) {
            var inner: String? = null
            if (ext == "zip") {
                inner = runCatching {
                    context.contentResolver.openInputStream(uri)?.use(RomRouter::sniffZip)
                }.getOrNull()
            } else if (ext == "7z") {
                inner = runCatching {
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@runCatching null
                    pfd.use { descriptor ->
                        val tempFile = File(context.cacheDir, "scan_temp_${uri.toString().hashCode()}.7z")
                        FileInputStream(descriptor.fileDescriptor).use { input ->
                            tempFile.outputStream().use { output -> input.copyTo(output) }
                        }
                        val result = RomRouter.sniff7z(tempFile)
                        tempFile.delete()
                        result
                    }
                }.getOrNull()
                if (inner == null) {
                    inner = when {
                        name.contains("nds", ignoreCase = true) || name.contains("black", ignoreCase = true) || name.contains("ds", ignoreCase = true) -> "nds"
                        name.contains("gba", ignoreCase = true) -> "gba"
                        name.contains("gbc", ignoreCase = true) -> "gbc"
                        name.contains("gb", ignoreCase = true) -> "gb"
                        else -> "nds"
                    }
                }
            }
            if (inner == null) return null
            val core = RomRouter.coreFor(inner) ?: return null
            return core to inner
        }
        val core = RomRouter.coreFor(ext) ?: return null
        return core to null
    }

    private fun children(tree: Uri, parentId: String): List<Child> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        val result = ArrayList<Child>()
        runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val isDirectory = cursor.getString(2) == Document.MIME_TYPE_DIR
                    result += Child(id, name, isDirectory)
                }
            }
        }
        return result
    }

    private companion object {
        const val MAX_DEPTH = 4
    }
}
