package com.khais42x.pocketlink.omni.library

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.khais42x.pocketlink.omni.core.CoreId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** State of the Omni library screen: the user's ROM folders and the games found in them. */
class ShellViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val scanner = RomScanner(application)

    var folders by mutableStateOf(prefs.getStringSet(KEY_FOLDERS, emptySet()).orEmpty().sorted())
        private set
    var games by mutableStateOf<List<RomEntry>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    var filter by mutableStateOf<CoreId?>(null)

    val visibleGames: List<RomEntry>
        get() = filter?.let { core -> games.filter { it.core == core } } ?: games

    init {
        rescan()
    }

    fun addFolder(uri: Uri) {
        saveFolders((folders + uri.toString()).distinct().sorted())
        rescan()
    }

    fun removeFolder(folder: String) {
        runCatching {
            getApplication<Application>().contentResolver.releasePersistableUriPermission(
                Uri.parse(folder),
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        saveFolders(folders - folder)
        rescan()
    }

    fun rescan() {
        if (scanning) return
        val current = folders
        viewModelScope.launch {
            scanning = true
            games = withContext(Dispatchers.IO) {
                current.flatMap { folder -> runCatching { scanner.scan(Uri.parse(folder)) }.getOrDefault(emptyList()) }
                    .distinctBy { it.uri }
                    .sortedWith(compareBy<RomEntry> { it.core.ordinal }.thenBy { it.title.lowercase() })
            }
            scanning = false
        }
    }

    private fun saveFolders(list: List<String>) {
        folders = list
        prefs.edit().putStringSet(KEY_FOLDERS, list.toSet()).apply()
    }

    private companion object {
        const val PREFS = "omni_library"
        const val KEY_FOLDERS = "folders"
    }
}
