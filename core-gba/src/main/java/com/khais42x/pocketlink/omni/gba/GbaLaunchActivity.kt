package com.khais42x.pocketlink.omni.gba

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.LibraryRepository
import dev.neofodere.agba.emulator.EmulatorActivity

/**
 * Entry point the Omni shell starts in the ":gba" process. It registers the chosen game
 * in aGBA's own library (the same record aGBA's folder scan would create) and opens
 * aGBA's unchanged EmulatorActivity on it, so save files, states, cheats, settings and the
 * RFU / Union Room link all behave exactly as in aGBA.
 */
class GbaLaunchActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rom = intent.data
        val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME)
        if (rom == null || displayName.isNullOrBlank()) {
            finish()
            return
        }

        val extension = (intent.getStringExtra(EXTRA_INNER_EXTENSION)
            ?: displayName.substringAfterLast('.', "")).lowercase()
        val platform = platformFor(extension)
        if (platform == null) {
            Toast.makeText(this, "Not a Game Boy or GBA game: $displayName", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        // GbaCore only passes IPS and UPS patches, the formats aGBA applies.
        val patch = intent.getStringExtra(EXTRA_PATCH)

        val baseName = displayName.substringBeforeLast('.', displayName)
        val game = Game(
            id = LibraryRepository.gameId(platform, baseName),
            title = baseName,
            platform = platform,
            uri = rom.toString(),
            fileName = displayName,
            patchUri = patch,
        )
        app.library.upsert(game)
        startActivity(EmulatorActivity.intentFor(this, game.id))
        finish()
    }

    private fun platformFor(extension: String): Platform? = when (extension) {
        "gba", "agb" -> Platform.GBA
        "gbc" -> Platform.GBC
        "gb" -> Platform.GB
        else -> null
    }

    companion object {
        const val EXTRA_DISPLAY_NAME = "com.khais42x.pocketlink.omni.gba.DISPLAY_NAME"
        const val EXTRA_INNER_EXTENSION = "com.khais42x.pocketlink.omni.gba.INNER_EXTENSION"
        const val EXTRA_PATCH = "com.khais42x.pocketlink.omni.gba.PATCH"
    }
}
