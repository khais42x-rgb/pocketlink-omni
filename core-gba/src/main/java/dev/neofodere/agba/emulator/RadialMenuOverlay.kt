package dev.neofodere.agba.emulator

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class RadialAction {
    REWIND, SAVE, LOAD, MENU, LAYOUT, PAD, FFWD, MUTE, FPS
}

@Composable
fun RadialMenuOverlay(
    fastForwardActive: Boolean,
    rewindActive: Boolean,
    muted: Boolean,
    showFps: Boolean,
    onAction: (RadialAction) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(300.dp)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull()
                                if (change != null && change.pressed) {
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val pos = change.position
                                    val dx = pos.x - center.x
                                    val dy = pos.y - center.y
                                    val dist = hypot(dx, dy)
                                    val radius = minOf(size.width, size.height) / 2f

                                    // Satellites (top-left MUTE, bottom-left FPS) hit-test
                                    if (dx < -radius * 0.4f && dy < -radius * 0.4f) {
                                        onAction(RadialAction.MUTE)
                                        onDismiss()
                                        change.consume()
                                    } else if (dx < -radius * 0.4f && dy > radius * 0.4f) {
                                        onAction(RadialAction.FPS)
                                        onDismiss()
                                        change.consume()
                                    } else if (dist <= radius * 0.38f) {
                                        onAction(RadialAction.FFWD)
                                        onDismiss()
                                        change.consume()
                                    } else if (dist <= radius) {
                                        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                        if (angle < 0) angle += 360f
                                        val adjusted = (angle + 120f) % 360f
                                        val index = (adjusted / 60f).toInt().coerceIn(0, 5)
                                        val action = when (index) {
                                            0 -> RadialAction.REWIND
                                            1 -> RadialAction.SAVE
                                            2 -> RadialAction.LOAD
                                            3 -> RadialAction.MENU
                                            4 -> RadialAction.LAYOUT
                                            else -> RadialAction.PAD
                                        }
                                        onAction(action)
                                        onDismiss()
                                        change.consume()
                                    }
                                }
                            }
                        }
                    },
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = minOf(size.width, size.height) / 2f
                val innerRadius = outerRadius * 0.38f

                // Draw outer segments background
                drawCircle(color = Color(0xFFC8C8CE), radius = outerRadius, center = center)
                drawCircle(color = Color(0xFF222226), radius = innerRadius, center = center)
            }
        }
    }
}
