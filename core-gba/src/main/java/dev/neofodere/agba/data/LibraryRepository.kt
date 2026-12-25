package dev.neofodere.agba.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import dev.neofodere.agba.core.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

data class PlayStats(
    val lastPlayedMs: Long = 0L,
    val playTimeMs: Long = 0L,
)

data class CoverFetchResult(
    val downloaded: Int,
    val missingCount: Int,
    val networkFailures: Int,
)

class LibraryRepository(private val context: Context, private val settings: Settings) {
    private val libraryFile = File(context.filesDir, "library.json")
    private val namesFile = File(context.filesDir, "names.json")
    private val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
    private val romCacheDir = File(context.cacheDir, "roms").apply { mkdirs() }
    private val recentFile = File(context.filesDir, "recent_games.json")
    private val playStatsFile = File(context.filesDir, "play_stats.json")

    private class Entry(val documentId: String, val name: String, val isDirectory: Boolean) {
        val extension: String get() = name.substringAfterLast('.', "").lowercase()
        val baseName: String get() = name.substringBeforeLast('.', name)
    }

    private fun loadNames(): Map<String, String> = runCatching {
        val json = JSONObject(namesFile.readText())
        json.keys().asSequence().associateWith { json.getString(it) }
    }.getOrDefault(emptyMap())

    private fun List<Game>.withNames(): List<Game> {
        val names = loadNames()
        if (names.isEmpty()) return this
        return map { game -> names[game.id]?.let { game.copy(title = it) } ?: game }
    }

    fun setTitle(id: String, title: String) {
        val names = loadNames().toMutableMap()
        val clean = title.trim()
        if (clean.isEmpty()) names.remove(id) else names[id] = clean
        val json = JSONObject()
        names.forEach { (key, value) -> json.put(key, value) }
        namesFile.writeText(json.toString())
    }

    fun recordPlayed(id: String) {
        val recent = recentIds().filterNot { it == id }.toMutableList()
        recent.add(0, id)
        recentFile.writeText(JSONArray(recent.take(50)).toString())

        val stats = playStats().toMutableMap()
        val current = stats[id] ?: PlayStats()
        stats[id] = current.copy(lastPlayedMs = System.currentTimeMillis())
        savePlayStats(stats)
    }

    fun addPlayTime(id: String, deltaMs: Long) {
        if (deltaMs <= 0L) return
        val stats = playStats().toMutableMap()
        val current = stats[id] ?: PlayStats()
        stats[id] = PlayStats(
            lastPlayedMs = System.currentTimeMillis(),
            playTimeMs = current.playTimeMs + deltaMs,
        )
        savePlayStats(stats)
    }

    fun playStats(): Map<String, PlayStats> = runCatching {
        val json = JSONObject(playStatsFile.readText())
        val map = LinkedHashMap<String, PlayStats>()
        for (key in json.keys()) {
            val obj = json.optJSONObject(key) ?: continue
            map[key] = PlayStats(
                lastPlayedMs = obj.optLong("last", 0L),
                playTimeMs = obj.optLong("time", 0L),
            )
        }
        map
    }.getOrDefault(emptyMap())

    private fun savePlayStats(stats: Map<String, PlayStats>) {
        val json = JSONObject()
        stats.forEach { (id, value) ->
            json.put(
                id,
                JSONObject()
                    .put("last", value.lastPlayedMs)
                    .put("time", value.playTimeMs),
            )
        }
        playStatsFile.writeText(json.toString())
    }

    fun recentIds(): List<String> = runCatching {
        val array = JSONArray(recentFile.readText())
        (0 until array.length()).map { array.getString(it) }
    }.getOrDefault(emptyList())

    fun hasCustomTitle(id: String): Boolean = loadNames().containsKey(id)

    fun cachedGames(): List<Game> =
        runCatching { Game.listFromJson(libraryFile.readText()) }.getOrDefault(emptyList()).withNames()
            .sortedBy { it.title.lowercase() }

    fun find(id: String): Game? = cachedGames().firstOrNull { it.id == id }

    /**
     * PocketLink Omni addition: registers one game picked in the Omni library, so that
     * EmulatorActivity can find it by id exactly as if aGBA's own scan had found it.
     */
    @Synchronized
    fun upsert(game: Game) {
        val rawGames = runCatching { Game.listFromJson(libraryFile.readText()) }.getOrDefault(emptyList())
        val existing = rawGames.firstOrNull { it.id == game.id }
        val updatedGame = if (existing != null) {
            existing.copy(
                uri = game.uri,
                fileName = game.fileName,
                patchUri = game.patchUri ?: existing.patchUri,
            )
        } else {
            game
        }
        val games = rawGames.filterNot { it.id == game.id } + updatedGame
        libraryFile.writeText(Game.listToJson(games.sortedBy { it.title.lowercase() }))
    }

    fun hasDirectories(): Boolean = Platform.entries.any { settings.romDirectory(it) != null }

    suspend fun scan(): List<Game> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, Game>()
        for (platform in Platform.entries) {
            val tree = settings.romDirectory(platform)?.let(Uri::parse) ?: continue
            scanTree(tree, platform, found)
        }
        val games = found.values.sortedBy { it.title.lowercase() }
        libraryFile.writeText(Game.listToJson(games))
        games.withNames().sortedBy { it.title.lowercase() }
    }

    private fun scanTree(tree: Uri, platform: Platform, out: MutableMap<String, Game>) {
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.addLast(DocumentsContract.getTreeDocumentId(tree) to 0)
        while (queue.isNotEmpty()) {
            val (parentId, depth) = queue.removeFirst()
            val entries = children(tree, parentId)
            val patches = entries
                .filter { !it.isDirectory && it.extension in PATCH_EXTENSIONS }
                .associateBy { it.baseName.lowercase() }
            for (entry in entries) {
                if (entry.name.startsWith(".")) continue
                if (entry.isDirectory) {
                    if (depth < MAX_DEPTH) queue.addLast(entry.documentId to depth + 1)
                    continue
                }
                if (entry.extension !in platform.extensions && entry.extension != "zip") continue
                val id = gameId(platform, entry.baseName)
                if (out.containsKey(id)) continue
                val patch = patches[entry.baseName.lowercase()]
                out[id] = Game(
                    id = id,
                    title = entry.baseName,
                    platform = platform,
                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, entry.documentId).toString(),
                    fileName = entry.name,
                    patchUri = patch?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it.documentId).toString() },
                )
            }
        }
    }

    private fun children(tree: Uri, parentId: String): List<Entry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        val entries = ArrayList<Entry>()
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(1) ?: continue
                    entries += Entry(cursor.getString(0), name, cursor.getString(2) == Document.MIME_TYPE_DIR)
                }
            }
        } catch (_: Exception) {
        }
        return entries
    }

    suspend fun openRom(game: Game): Int? = withContext(Dispatchers.IO) {
        runCatching {
            if (game.isArchive) {
                val file = extractArchive(game) ?: return@runCatching null
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).detachFd()
            } else {
                context.contentResolver.openFileDescriptor(Uri.parse(game.uri), "r")?.detachFd()
            }
        }.getOrNull()
    }

    fun openPatch(game: Game): Int {
        val uri = game.patchUri ?: return -1
        return runCatching {
            context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.detachFd()
        }.getOrNull() ?: -1
    }

    private fun extractArchive(game: Game): File? {
        val target = File(romCacheDir, game.id)
        val stream = context.contentResolver.openInputStream(Uri.parse(game.uri)) ?: return null
        ZipInputStream(stream.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val extension = entry.name.substringAfterLast('.', "").lowercase()
                if (entry.isDirectory || extension !in ROM_EXTENSIONS) continue
                FileOutputStream(target).use { zip.copyTo(it) }
                return target
            }
        }
        return null
    }

    fun coverFile(id: String): File = File(coversDir, "$id.jpg")

    fun coverVersion(id: String): Long = coverFile(id).let { if (it.exists()) it.lastModified() else 0L }

    private fun hasValidCover(id: String): Boolean {
        val file = coverFile(id)
        if (!file.exists() || file.length() == 0L) return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }

    suspend fun fetchMissingCovers(games: List<Game>): CoverFetchResult = withContext(Dispatchers.IO) {
        var downloaded = 0
        var missingCount = 0
        var networkFailures = 0
        for (game in games) {
            if (hasValidCover(game.id)) continue
            coverFile(game.id).delete()
            missingCount++
            when (fetchCover(game)) {
                FetchStatus.DOWNLOADED -> downloaded++
                FetchStatus.NOT_FOUND -> Unit
                FetchStatus.NETWORK_ERROR -> networkFailures++
            }
        }
        CoverFetchResult(downloaded, missingCount, networkFailures)
    }

    private enum class FetchStatus { DOWNLOADED, NOT_FOUND, NETWORK_ERROR }

    private fun fetchCover(game: Game): FetchStatus {
        val githubRepo = when (game.platform) {
            Platform.GBA -> "Nintendo_-_Game_Boy_Advance"
            Platform.GBC -> "Nintendo_-_Game_Boy_Color"
            Platform.GB -> "Nintendo_-_Game_Boy"
        }
        val libretroConsole = when (game.platform) {
            Platform.GBA -> "Nintendo%20-%20Game%20Boy%20Advance"
            Platform.GBC -> "Nintendo%20-%20Game%20Boy%20Color"
            Platform.GB -> "Nintendo%20-%20Game%20Boy"
        }
        val candidates = artworkTitles(game)
        val collections = listOf("Named_Boxarts", "Named_Titles", "Named_Logos")
        val baseUrls = listOf(
            "https://raw.githubusercontent.com/libretro-thumbnails/$githubRepo/master",
            "https://thumbnails.libretro.com/$libretroConsole",
        )
        var hadNetworkError = false
        var gotHttpResponse = false

        for (baseUrl in baseUrls) {
            var baseReachable = true
            for (collection in collections) {
                for (title in candidates) {
                    val encodedTitle = Uri.encode(sanitizeLibretroTitle(title), "-_.~()'!")
                    val url = "$baseUrl/$collection/$encodedTitle.png"
                    val bytes = downloadImageBytes(url)
                    if (bytes == null) {
                        gotHttpResponse = true
                        continue
                    }
                    if (bytes.isEmpty()) {
                        hadNetworkError = true
                        baseReachable = false
                        break
                    }
                    gotHttpResponse = true
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                    try {
                        val scale = minOf(1f, COVER_SIZE.toFloat() / maxOf(bitmap.width, bitmap.height))
                        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(
                            bitmap,
                            (bitmap.width * scale).toInt().coerceAtLeast(1),
                            (bitmap.height * scale).toInt().coerceAtLeast(1),
                            true,
                        ) else bitmap
                        FileOutputStream(coverFile(game.id)).use {
                            scaled.compress(Bitmap.CompressFormat.JPEG, 90, it)
                        }
                        if (scaled !== bitmap) scaled.recycle()
                        bitmap.recycle()
                        return FetchStatus.DOWNLOADED
                    } catch (_: Exception) {
                        bitmap.recycle()
                    }
                }
                if (!baseReachable) break
            }
        }
        return if (!gotHttpResponse && hadNetworkError) FetchStatus.NETWORK_ERROR else FetchStatus.NOT_FOUND
    }

    private fun downloadImageBytes(urlString: String): ByteArray? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 10000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PocketLinkGBA/1.0")
            }
            connection.connect()
            val code = connection.responseCode
            if (code !in 200..299) {
                null
            } else {
                connection.inputStream.use { it.readBytes() }.takeIf { it.isNotEmpty() }
            }
        } catch (_: IOException) {
            ByteArray(0)
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun artworkTitles(game: Game): List<String> {
        val rawTitles = listOf(
            game.title.trim(),
            game.fileName.substringBeforeLast('.', game.fileName).trim(),
        ).filter { it.isNotBlank() }

        val candidates = LinkedHashSet<String>()
        for (raw in rawTitles) {
            val ascii = raw.replace("Pokémon", "Pokemon").replace("pokémon", "pokemon")
            candidates += raw
            candidates += ascii

            val noPrefix = ascii.replace(Regex("^\\d{3,4}\\s*-\\s*"), "").trim()
            if (noPrefix.isNotBlank()) candidates += noPrefix

            val stripped = noPrefix
                .replace(Regex("\\s*\\((?:USA|Europe|Japan|World|Rev[^)]*|En[^)]*|Beta[^)]*|Proto[^)]*)\\)", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*\\[(?:!|b\\d*|h[^]]*|t[^]]*|f[^]]*|a\\d*)]", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            val fullyCleaned = noPrefix
                .replace(Regex("\\s*(\\([^)]*\\)|\\[[^]]*])"), "")
                .replace(Regex("\\s+"), " ")
                .trim()

            if (stripped.isNotBlank()) candidates += stripped
            if (fullyCleaned.isNotBlank()) {
                val baseTitles = LinkedHashSet<String>()
                baseTitles += fullyCleaned
                if (fullyCleaned.startsWith("Pokemon ", ignoreCase = true) && !fullyCleaned.contains(" - ")) {
                    val sub = fullyCleaned.substring(8).trim()
                    if (sub.isNotBlank()) {
                        baseTitles += "Pokemon - $sub"
                        if (!sub.endsWith("Version", ignoreCase = true)) {
                            baseTitles += "Pokemon - $sub Version"
                        }
                    }
                }
                for (base in baseTitles) {
                    candidates += base
                    listOf("USA", "USA, Europe", "Europe", "World", "Japan").forEach { region ->
                        candidates += "$base ($region)"
                    }
                }
            }
        }
        return candidates.filter { it.isNotBlank() }
    }

    private fun sanitizeLibretroTitle(title: String): String {
        val invalid = setOf('&', '*', '/', ':', '`', '<', '>', '?', '|', '"')
        return title.map { if (it in invalid || it.code == 92) '_' else it }.joinToString("")
    }

    suspend fun setCover(id: String, source: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= COVER_SIZE && bounds.outHeight / (sample * 2) >= COVER_SIZE) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = context.contentResolver.openInputStream(source)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return@runCatching false
            val scale = COVER_SIZE.toFloat() / maxOf(bitmap.width, bitmap.height)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
            } else {
                bitmap
            }
            FileOutputStream(coverFile(id)).use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        }.getOrDefault(false)
    }

    fun removeCover(id: String) {
        coverFile(id).delete()
    }

    fun loadCover(id: String, maxSize: Int): Bitmap? {
        val file = coverFile(id)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSize && bounds.outHeight / (sample * 2) >= maxSize) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    companion object {
        private const val MAX_DEPTH = 4
        private const val COVER_SIZE = 512
        private val PATCH_EXTENSIONS = setOf("ips", "ups")
        private val ROM_EXTENSIONS = setOf("gb", "gbc", "gba", "agb")

        fun gameId(platform: Platform, baseName: String): String {
            val digest = MessageDigest.getInstance("SHA-1").digest("${platform.id}/$baseName".toByteArray())
            return digest.take(8).joinToString("") { "%02x".format(it) }
        }
    }
}
