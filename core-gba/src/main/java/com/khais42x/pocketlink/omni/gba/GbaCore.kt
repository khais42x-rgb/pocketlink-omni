package com.khais42x.pocketlink.omni.gba

import android.content.Context
import android.content.Intent
import com.khais42x.pocketlink.omni.core.CoreCapabilities
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.EmulatorCore
import com.khais42x.pocketlink.omni.core.LaunchRequest

import com.khais42x.pocketlink.omni.core.MultiplayerRequest
import dev.neofodere.agba.settings.Page
import dev.neofodere.agba.settings.SettingsActivity

/** GB / GBC / GBA core: aGBA (mGBA 0.11.0) with the PocketLink RFU / Union Room link. */
class GbaCore : EmulatorCore {
    override val id: CoreId = CoreId.GBA

    override val extensions: Set<String> = setOf("gba", "agb", "gbc", "gb")

    override val capabilities = CoreCapabilities(
        saveStates = true,
        rewind = true,
        cheats = true,
        localLink = true,
        onlineLink = true,
    )

    override fun launchIntent(context: Context, request: LaunchRequest): Intent =
        Intent(context, GbaLaunchActivity::class.java)
            .setData(request.rom)
            .putExtra(GbaLaunchActivity.EXTRA_DISPLAY_NAME, request.displayName)
            .putExtra(GbaLaunchActivity.EXTRA_INNER_EXTENSION, request.innerExtension)
            .putExtra(GbaLaunchActivity.EXTRA_PATCH, supportedPatch(request))

    override fun settingsIntent(context: Context): Intent =
        SettingsActivity.intentFor(context)

    // replaced by GbaMultiplayerActivity in Prompt H3
    override fun multiplayerIntent(context: Context, request: MultiplayerRequest): Intent =
        SettingsActivity.intentFor(context, Page.MULTIPLAYER)

    // aGBA only applies IPS and UPS patches.
    private fun supportedPatch(request: LaunchRequest): String? {
        val name = request.patchName ?: return null
        val extension = name.substringAfterLast('.', "").lowercase()
        return if (extension in setOf("ips", "ups")) request.patch?.toString() else null
    }
}
