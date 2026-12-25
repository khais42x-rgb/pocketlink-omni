package com.khais42x.pocketlink.omni.gba

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import dev.neofodere.agba.app
import dev.neofodere.agba.core.Platform
import dev.neofodere.agba.data.Game
import dev.neofodere.agba.data.GameIdResolver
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

        val innerExt = intent.getStringExtra(EXTRA_INNER_EXTENSION)
        val resolved = GameIdResolver.resolve(displayName, innerExt)
        val platform = resolved.platform
        if (platform == null) {
            Toast.makeText(this, "Not a Game Boy or GBA game: $displayName", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        // GbaCore only passes IPS and UPS patches, the formats aGBA applies.
        val patch = intent.getStringExtra(EXTRA_PATCH)

        val game = Game(
            id = resolved.gameId,
            title = resolved.baseName,
            platform = platform,
            uri = rom.toString(),
            fileName = displayName,
            patchUri = patch,
        )
        app.library.upsert(game)
        startActivity(EmulatorActivity.intentFor(this, game.id))
        finish()
    }

    companion object {
        const val EXTRA_DISPLAY_NAME = "com.khais42x.pocketlink.omni.gba.DISPLAY_NAME"
        const val EXTRA_INNER_EXTENSION = "com.khais42x.pocketlink.omni.gba.INNER_EXTENSION"
        const val EXTRA_PATCH = "com.khais42x.pocketlink.omni.gba.PATCH"
    }
}
