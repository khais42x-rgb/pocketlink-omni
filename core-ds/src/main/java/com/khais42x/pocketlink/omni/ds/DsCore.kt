package com.khais42x.pocketlink.omni.ds

import android.content.Context
import android.content.Intent
import com.khais42x.pocketlink.omni.core.CoreCapabilities
import com.khais42x.pocketlink.omni.core.CoreId
import com.khais42x.pocketlink.omni.core.EmulatorCore
import com.khais42x.pocketlink.omni.core.LaunchRequest
import com.khais42x.pocketlink.omni.core.MultiplayerMode
import com.khais42x.pocketlink.omni.core.MultiplayerRequest
import me.magnum.melonds.multiplayer.MultiplayerActivity
import me.magnum.melonds.ui.emulator.EmulatorActivity
import me.magnum.melonds.ui.settings.SettingsActivity

class DsCore : EmulatorCore {
    override val id: CoreId = CoreId.DS

    override val extensions: Set<String> = setOf("nds", "ndz")

    override val capabilities = CoreCapabilities(
        saveStates = true,
        rewind = true,
        cheats = true,
        localLink = true,
        onlineLink = true,
    )

    override fun launchIntent(context: Context, request: LaunchRequest): Intent =
        Intent(context, EmulatorActivity::class.java)
            .setData(request.rom)

    override fun settingsIntent(context: Context): Intent =
        Intent(context, SettingsActivity::class.java)

    override fun multiplayerIntent(context: Context, request: MultiplayerRequest): Intent {
        val intent = Intent(context, MultiplayerActivity::class.java)
        if (request.mode == MultiplayerMode.JOIN && !request.joinCode.isNullOrEmpty()) {
            intent.putExtra(MultiplayerActivity.EXTRA_JOIN, request.joinCode)
        }
        return intent
    }
}
