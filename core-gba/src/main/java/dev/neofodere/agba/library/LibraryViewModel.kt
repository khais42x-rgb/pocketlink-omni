package dev.neofodere.agba.library

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.neofodere.agba.AgbaApp
import dev.neofodere.agba.R
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.ViewMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    // PocketLink Omni change: AgbaApp is no longer the Application (see AgbaApp.kt).
    private val app = AgbaApp.get(application)

    var games by mutableStateOf(app.library.cachedGames())
        private set
    var scanning by mutableStateOf(false)
        private set
    var hasDirectories by mutableStateOf(app.library.hasDirectories())
        private set
    var coverRevision by mutableIntStateOf(0)
        private set
    var viewMode by mutableStateOf(app.settings.viewMode)
        private set
    var platform by mutableStateOf<Platform?>(null)
    var query by mutableStateOf("")
    var recentIds by mutableStateOf(app.library.recentIds())
        private set
    var playStats by mutableStateOf(app.library.playStats())
        private set
    var recentSort by mutableStateOf(false)
        private set
    var fetchingCovers by mutableStateOf(false)
        private set

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages = _toastMessages.asSharedFlow()

    fun refresh() {
        if (scanning) return
        viewModelScope.launch {
            scanning = true
            try {
                hasDirectories = app.library.hasDirectories()
                games = app.library.scan()
                recentIds = app.library.recentIds()
                playStats = app.library.playStats()
                fetchMissingCovers(auto = true)
            } finally {
                scanning = false
            }
        }
    }

    fun reloadStats() {
        recentIds = app.library.recentIds()
        playStats = app.library.playStats()
    }

    fun fetchMissingCovers(auto: Boolean = false) {
        if (fetchingCovers) return
        if (games.isEmpty()) {
            if (!auto) _toastMessages.tryEmit(app.getString(R.string.no_games))
            return
        }
        viewModelScope.launch {
            fetchingCovers = true
            try {
                val result = app.library.fetchMissingCovers(games)
                if (result.downloaded > 0) {
                    coverRevision++
                }
                if (!auto || result.downloaded > 0) {
                    val message = when {
                        result.downloaded > 0 ->
                            app.getString(R.string.covers_fetched_n, result.downloaded)
                        result.missingCount == 0 ->
                            app.getString(R.string.covers_all_present)
                        result.networkFailures > 0 && result.networkFailures == result.missingCount ->
                            app.getString(R.string.covers_network_failed)
                        else ->
                            app.getString(R.string.covers_none_matched)
                    }
                    _toastMessages.tryEmit(message)
                }
            } finally {
                fetchingCovers = false
            }
        }
    }

    val settings get() = app.settings

    fun saveLinkSettings(mode: String, host: String, port: Int, roomCode: String, localGameId: String? = settings.linkLocalGameId) {
        settings.linkMode = mode
        settings.linkHost = host.trim()
        settings.linkPort = port
        settings.linkRoomCode = roomCode
        settings.linkLocalGameId = localGameId
    }

    fun markPlayed(game: Game) {
        app.library.recordPlayed(game.id)
        recentIds = app.library.recentIds()
        playStats = app.library.playStats()
    }

    fun toggleSort() {
        recentSort = !recentSort
    }

    fun toggleViewMode() {
        viewMode = if (viewMode == ViewMode.COVERS) ViewMode.LIST else ViewMode.COVERS
        app.settings.viewMode = viewMode
    }

    fun setCover(game: Game, source: Uri) {
        viewModelScope.launch {
            if (app.library.setCover(game.id, source)) coverRevision++
        }
    }

    fun removeCover(game: Game) {
        app.library.removeCover(game.id)
        coverRevision++
    }

    fun rename(game: Game, title: String) {
        app.library.setTitle(game.id, title)
        games = app.library.cachedGames()
    }

    fun hasCustomTitle(game: Game): Boolean = app.library.hasCustomTitle(game.id)

    fun hasCover(game: Game): Boolean = app.library.coverFile(game.id).exists()

    fun loadCover(game: Game, size: Int): Bitmap? = app.library.loadCover(game.id, size)
}
