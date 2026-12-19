package dev.neofodere.agba

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import dev.neofodere.agba.data.CheatStore
import dev.neofodere.agba.data.LibraryRepository
import dev.neofodere.agba.data.Settings
import dev.neofodere.agba.data.StateStore

/**
 * PocketLink Omni change: in aGBA this class was the app's Application. Omni has a
 * single Application class in :app, so this is now a per-process holder with the same
 * members, and `Context.app` keeps working everywhere in aGBA's code unchanged.
 * (The :gba process is the only process that touches it.)
 */
class AgbaApp private constructor(context: Context) {
    private val appContext: Context = context.applicationContext

    val settings by lazy { Settings(appContext) }
    val library by lazy { LibraryRepository(appContext, settings) }
    val cheats by lazy { CheatStore(appContext) }
    val states by lazy { StateStore(appContext) }
    val themeMode by lazy { mutableStateOf(settings.themeMode) }

    // aGBA's LibraryViewModel calls app.getString(...), which the Application used to provide.
    fun getString(resId: Int): String = appContext.getString(resId)

    fun getString(resId: Int, vararg formatArgs: Any): String = appContext.getString(resId, *formatArgs)

    companion object {
        @Volatile
        private var instance: AgbaApp? = null

        fun get(context: Context): AgbaApp =
            instance ?: synchronized(this) {
                instance ?: AgbaApp(context).also { instance = it }
            }
    }
}

val Context.app: AgbaApp get() = AgbaApp.get(this)
