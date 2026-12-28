package me.magnum.melonds.ui.emulator.render

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import androidx.annotation.RequiresApi

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class ChoreographerVSyncFrameRenderer(
    private val frameRenderCoordinator: FrameRenderCoordinator,
) : ChoreographerFrameRenderer, Choreographer.VsyncCallback {

    private var isRendering = false
    @Volatile private var lastVsyncTimeMs = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val backgroundHeartbeatRunnable = object : Runnable {
        override fun run() {
            if (isRendering && me.magnum.melonds.multiplayer.phantom.PhantomPlayer.current != null) {
                val now = SystemClock.uptimeMillis()
                if (now - lastVsyncTimeMs > 25L) {
                    frameRenderCoordinator.renderFrame(null)
                }
                handler.postDelayed(this, 16L)
            }
        }
    }

    override fun startRendering() {
        if (isRendering) {
            return
        }

        isRendering = true
        lastVsyncTimeMs = SystemClock.uptimeMillis()
        Choreographer.getInstance().postVsyncCallback(this)
        handler.postDelayed(backgroundHeartbeatRunnable, 16L)
    }

    override fun stopRendering() {
        isRendering = false
        handler.removeCallbacks(backgroundHeartbeatRunnable)
        Choreographer.getInstance().removeVsyncCallback(this)
        frameRenderCoordinator.cancelPendingFrameRender()
    }

    override fun onVsync(data: Choreographer.FrameData) {
        if (!isRendering) {
            return
        }
        lastVsyncTimeMs = SystemClock.uptimeMillis()

        val frameDelta = data.preferredFrameTimeline.deadlineNanos - data.frameTimeNanos
        val frameDeadline = if (frameDelta > ChoreographerFrameRenderer.DEADLINE_FRAME_TIME_THRESHOLD) {
            data.preferredFrameTimeline.deadlineNanos
        } else {
            null
        }

        frameRenderCoordinator.renderFrame(frameDeadline)
        if (isRendering) {
            Choreographer.getInstance().postVsyncCallback(this)
        }
    }
}
