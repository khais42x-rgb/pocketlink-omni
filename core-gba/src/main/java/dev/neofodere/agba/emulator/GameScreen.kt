package dev.neofodere.agba.emulator

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.view.Surface
import android.view.View
import dev.neofodere.agba.data.ScaleMode
import dev.neofodere.agba.data.VideoFilter
import kotlin.math.floor
import kotlin.math.min

interface GameScreen {
    val view: View
    var scaleMode: ScaleMode
    var filter: VideoFilter
    var topAligned: Boolean
    var safeInsets: Rect
    var onFrameRate: (Int) -> Unit

    fun onResume()
    fun onPause()
    fun setPaused(paused: Boolean)
    fun snapshot(): Bitmap?
}

class Viewport(val x: Int, val y: Int, val width: Int, val height: Int)

fun computeViewport(
    surfaceWidth: Int,
    surfaceHeight: Int,
    frameWidth: Int,
    frameHeight: Int,
    mode: ScaleMode,
    topAligned: Boolean,
    safeLeft: Int = 0,
    safeTop: Int = 0,
    safeRight: Int = 0,
    safeBottom: Int = 0,
): Viewport {
    if (mode == ScaleMode.STRETCH) {
        return Viewport(0, 0, surfaceWidth, surfaceHeight)
    }
    val availWidth = (surfaceWidth - safeLeft - safeRight).coerceAtLeast(1)
    val availHeight = (surfaceHeight - safeTop - safeBottom).coerceAtLeast(1)
    var scale = min(availWidth.toFloat() / frameWidth, availHeight.toFloat() / frameHeight)
    if (mode == ScaleMode.INTEGER && scale >= 1f) scale = floor(scale)
    val width = (frameWidth * scale).toInt().coerceAtLeast(1)
    val height = (frameHeight * scale).toInt().coerceAtLeast(1)
    val x = safeLeft + (availWidth - width) / 2
    val y = if (topAligned) safeTop else safeTop + (availHeight - height) / 2
    return Viewport(x, y, width, height)
}

class FrameRateCounter(private val report: () -> (Int) -> Unit) {
    private var frames = 0
    private var start = 0L

    fun tick() {
        val now = System.nanoTime()
        if (start == 0L) start = now
        frames++
        if (now - start >= 1_000_000_000L) {
            report()(frames)
            frames = 0
            start = now
        }
    }
}

internal fun applyPreferredFrameRate(surface: Surface) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            surface.setFrameRate(
                60f,
                Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS,
            )
        }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
        }
    }
}
