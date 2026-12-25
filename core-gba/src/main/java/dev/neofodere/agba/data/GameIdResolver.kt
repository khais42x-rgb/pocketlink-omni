package dev.neofodere.agba.data

import dev.neofodere.agba.core.Platform

data class GameResolveResult(
    val platform: Platform?,
    val gameId: String,
    val baseName: String,
)

object GameIdResolver {
    fun resolve(displayName: String, innerExtension: String? = null): GameResolveResult {
        val ext = (innerExtension ?: displayName.substringAfterLast('.', "")).lowercase()
        val platform = when (ext) {
            "gba", "agb" -> Platform.GBA
            "gbc" -> Platform.GBC
            "gb" -> Platform.GB
            else -> Platform.GBA
        }
        val baseName = displayName.substringBeforeLast('.', displayName)
        val gameId = LibraryRepository.gameId(platform, baseName)
        return GameResolveResult(platform, gameId, baseName)
    }
}
