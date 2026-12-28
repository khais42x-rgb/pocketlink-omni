package me.magnum.melonds.ui.emulator.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import me.magnum.melonds.ui.theme.SpaceGrotesk
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class RadialAction {
    FAST_FORWARD,
    LID,
    TOUCH_TOGGLE,
    SAVE_STATE,
    LAYOUT_CYCLE,
    FULL_MENU,
    SWAP_SCREENS,
    LOAD_STATE,
    TOGGLE_PAD,
    MUTE_AUDIO,
    MIC_BLOW,
    TOGGLE_FPS,
    ONLINE_ROOM
}

@Composable
fun RadialMenuOverlay(
    isOpen: Boolean,
    isMuted: Boolean = false,
    isMicActive: Boolean = false,
    isFpsVisible: Boolean = false,
    onAction: (RadialAction) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        RadialMenuContent(
            isMuted = isMuted,
            isMicActive = isMicActive,
            isFpsVisible = isFpsVisible,
            onAction = onAction,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun RadialMenuContent(
    isMuted: Boolean,
    isMicActive: Boolean,
    isFpsVisible: Boolean,
    onAction: (RadialAction) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }

    val textMeasurer = rememberTextMeasurer()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { onDismiss() }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = Color(0xD008070A))
        }

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val clusterDp = (minOf(maxWidth, maxHeight) * 0.64f).coerceIn(320.dp, 400.dp)

            Box(
                modifier = Modifier
                    .size(clusterDp)
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 36.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val minDim = minOf(size.width, size.height)
                            val wheelDiameter = minDim * 0.78f
                            val wheelRadius = wheelDiameter / 2f
                            val innerRadius = wheelRadius * 0.34f
                            val satRadius = 27f * density
                            val satDist = wheelRadius * 1.20f
                            val diag = 0.7071f * satDist

                            val dx = offset.x - center.x
                            val dy = offset.y - center.y
                            val dist = sqrt(dx * dx + dy * dy)

                            val satOffsets = listOf(
                                RadialAction.MUTE_AUDIO to Offset(center.x - diag, center.y - diag),
                                RadialAction.MIC_BLOW to Offset(center.x + diag, center.y - diag),
                                RadialAction.TOGGLE_FPS to Offset(center.x - diag, center.y + diag),
                                RadialAction.ONLINE_ROOM to Offset(center.x + diag, center.y + diag)
                            )

                            var clickedSat: RadialAction? = null
                            for ((action, satCenter) in satOffsets) {
                                val sdx = offset.x - satCenter.x
                                val sdy = offset.y - satCenter.y
                                if (sqrt(sdx * sdx + sdy * sdy) <= satRadius) {
                                    clickedSat = action
                                    break
                                }
                            }

                            if (clickedSat != null) {
                                onAction(clickedSat)
                                if (clickedSat != RadialAction.MUTE_AUDIO && clickedSat != RadialAction.MIC_BLOW && clickedSat != RadialAction.TOGGLE_FPS) {
                                    onDismiss()
                                }
                                return@detectTapGestures
                            }

                            if (dist <= innerRadius) {
                                onAction(RadialAction.FAST_FORWARD)
                                onDismiss()
                                return@detectTapGestures
                            }

                            if (dist <= wheelRadius) {
                                var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                if (angleDeg < 0) angleDeg += 360f
                                val adjustedAngle = (angleDeg + 112.5f) % 360f
                                val sliceIndex = (adjustedAngle / 45f).toInt() % 8
                                val sliceActions = listOf(
                                    RadialAction.LID,
                                    RadialAction.TOUCH_TOGGLE,
                                    RadialAction.SAVE_STATE,
                                    RadialAction.LAYOUT_CYCLE,
                                    RadialAction.FULL_MENU,
                                    RadialAction.SWAP_SCREENS,
                                    RadialAction.LOAD_STATE,
                                    RadialAction.TOGGLE_PAD
                                )
                                onAction(sliceActions[sliceIndex])
                                onDismiss()
                                return@detectTapGestures
                            }

                            onDismiss()
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val minDim = minOf(size.width, size.height)
                    val wheelDiameter = minDim * 0.78f
                    val wheelRadius = wheelDiameter / 2f
                    val innerRadius = wheelRadius * 0.34f
                    val satRadius = 27f * density
                    val satDist = wheelRadius * 1.20f
                    val diag = 0.7071f * satDist

                    val pieColor = Color(0xFFC8C8CE)
                    val dividerColor = Color(0xFF18181B)
                    val iconColor = Color(0xFF18181B)

                    for (i in 0 until 8) {
                        val startAngle = -112.5f + i * 45f
                        val path = Path().apply {
                            arcTo(
                                rect = Rect(
                                    center.x - wheelRadius,
                                    center.y - wheelRadius,
                                    center.x + wheelRadius,
                                    center.y + wheelRadius
                                ),
                                startAngleDegrees = startAngle,
                                sweepAngleDegrees = 45f,
                                forceMoveTo = false
                            )
                            arcTo(
                                rect = Rect(
                                    center.x - innerRadius,
                                    center.y - innerRadius,
                                    center.x + innerRadius,
                                    center.y + innerRadius
                                ),
                                startAngleDegrees = startAngle + 45f,
                                sweepAngleDegrees = -45f,
                                forceMoveTo = false
                            )
                            close()
                        }
                        drawPath(path, color = pieColor)
                        drawPath(path, color = dividerColor, style = Stroke(width = 3.5f))
                    }

                    drawCircle(color = Color(0xFF9A9AA0), radius = innerRadius, center = center)
                    drawCircle(color = dividerColor, radius = innerRadius, center = center, style = Stroke(width = 3.5f))

                    drawFastForwardIcon(center, 20f * density, iconColor)
                    val ffLabel = textMeasurer.measure("FFWD", style = TextStyle(color = iconColor, fontSize = 11.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold))
                    drawText(ffLabel, topLeft = Offset(center.x - ffLabel.size.width / 2f, center.y + 5f * density))

                    val sliceLabels = listOf("LID", "TOUCH", "SAVE", "LAYOUT", "MENU", "SWAP", "LOAD", "PAD")
                    for (i in 0 until 8) {
                        val midAngleRad = Math.toRadians((-90.0 + i * 45.0))
                        val labelRadius = innerRadius + (wheelRadius - innerRadius) * 0.48f
                        val lx = center.x + (labelRadius * cos(midAngleRad)).toFloat()
                        val ly = center.y + (labelRadius * sin(midAngleRad)).toFloat()
                        val sliceCenter = Offset(lx, ly)

                        when (i) {
                            0 -> drawLidIcon(sliceCenter, 20f * density, iconColor)
                            1 -> drawTouchIcon(sliceCenter, 20f * density, iconColor)
                            2 -> drawSaveIcon(sliceCenter, 20f * density, iconColor)
                            3 -> drawLayoutIcon(sliceCenter, 20f * density, iconColor)
                            4 -> drawMenuIcon(sliceCenter, 20f * density, iconColor)
                            5 -> drawSwapIcon(sliceCenter, 20f * density, iconColor)
                            6 -> drawLoadIcon(sliceCenter, 20f * density, iconColor)
                            7 -> drawPadIcon(sliceCenter, 20f * density, iconColor)
                        }

                        val labelResult = textMeasurer.measure(sliceLabels[i], style = TextStyle(color = iconColor, fontSize = 11.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold))
                        drawText(labelResult, topLeft = Offset(lx - labelResult.size.width / 2f, ly + 5f * density))
                    }

                    // 4 Corner Satellites in Matte-Grey (#C8C8CE)
                    val satBadges = listOf(
                        Triple("MUTE", Offset(center.x - diag, center.y - diag), 0),
                        Triple("MIC", Offset(center.x + diag, center.y - diag), 1),
                        Triple("FPS", Offset(center.x - diag, center.y + diag), 2),
                        Triple("ROOM", Offset(center.x + diag, center.y + diag), 3)
                    )

                    for ((label, satCenter, type) in satBadges) {
                        val badgeBg = if (type == 1 && isMicActive) Color(0xFF4F8A2F) else Color(0xFFC8C8CE)
                        val badgeIconColor = if (type == 1 && isMicActive) Color.White else iconColor

                        drawCircle(color = badgeBg, radius = satRadius, center = satCenter)
                        drawCircle(color = dividerColor, radius = satRadius, center = satCenter, style = Stroke(width = 3.5f))

                        when (type) {
                            0 -> drawMuteIcon(satCenter, 20f * density, badgeIconColor, isMuted)
                            1 -> drawMicIcon(satCenter, 20f * density, badgeIconColor, isMicActive)
                            2 -> drawFpsIcon(satCenter, 20f * density, badgeIconColor, isFpsVisible)
                            3 -> drawRoomIcon(satCenter, 20f * density, badgeIconColor)
                        }

                        val satLabelRes = textMeasurer.measure(label, style = TextStyle(color = badgeIconColor, fontSize = 9.5.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold))
                        drawText(satLabelRes, topLeft = Offset(satCenter.x - satLabelRes.size.width / 2f, satCenter.y + 5f * density))
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawFastForwardIcon(center: Offset, sizePx: Float, color: Color) {
    val h = sizePx * 0.6f
    val path1 = Path().apply {
        moveTo(center.x - h, center.y - h / 2f - 4f)
        lineTo(center.x - 1f, center.y - 4f)
        lineTo(center.x - h, center.y + h / 2f - 4f)
        close()
    }
    val path2 = Path().apply {
        moveTo(center.x, center.y - h / 2f - 4f)
        lineTo(center.x + h - 1f, center.y - 4f)
        lineTo(center.x, center.y + h / 2f - 4f)
        close()
    }
    drawPath(path1, color)
    drawPath(path2, color)
}

private fun DrawScope.drawLidIcon(center: Offset, sizePx: Float, color: Color) {
    val w = sizePx * 0.7f
    val h = sizePx * 0.32f
    val cy = center.y - 3f
    drawRoundRect(color, topLeft = Offset(center.x - w / 2f, cy - h - 1f), size = Size(w, h), cornerRadius = CornerRadius(2f, 2f), style = Stroke(width = 2f))
    drawRoundRect(color, topLeft = Offset(center.x - w / 2f, cy + 1f), size = Size(w, h), cornerRadius = CornerRadius(2f, 2f), style = Stroke(width = 2f))
    drawLine(color, start = Offset(center.x - w / 2f, cy), end = Offset(center.x + w / 2f, cy), strokeWidth = 2f)
}

private fun DrawScope.drawTouchIcon(center: Offset, sizePx: Float, color: Color) {
    val cy = center.y - 3f
    val r = sizePx * 0.3f
    drawCircle(color, radius = r, center = Offset(center.x, cy), style = Stroke(width = 2f))
    drawCircle(color, radius = 2f, center = Offset(center.x, cy))
    drawLine(color, start = Offset(center.x + 3f, cy + 3f), end = Offset(center.x + r + 3f, cy + r + 3f), strokeWidth = 2.5f)
}

private fun DrawScope.drawSaveIcon(center: Offset, sizePx: Float, color: Color) {
    val cy = center.y - 3f
    val w = sizePx * 0.65f
    val h = sizePx * 0.65f
    drawRoundRect(color, topLeft = Offset(center.x - w / 2f, cy - h / 2f), size = Size(w, h), cornerRadius = CornerRadius(2f, 2f), style = Stroke(width = 2f))
    drawRect(color, topLeft = Offset(center.x - w / 4f, cy - h / 2f), size = Size(w / 2f, h * 0.35f))
    val arrow = Path().apply {
        moveTo(center.x - 2f, cy)
        lineTo(center.x + 2f, cy)
        lineTo(center.x + 2f, cy + 3f)
        lineTo(center.x + 4f, cy + 3f)
        lineTo(center.x, cy + 7f)
        lineTo(center.x - 4f, cy + 3f)
        lineTo(center.x - 2f, cy + 3f)
        close()
    }
    drawPath(arrow, color)
}

private fun DrawScope.drawLayoutIcon(center: Offset, sizePx: Float, color: Color) {
    val cy = center.y - 3f
    val w = sizePx * 0.32f
    val h = sizePx * 0.55f
    drawRoundRect(color, topLeft = Offset(center.x - w - 2f, cy - h / 2f), size = Size(w, h), cornerRadius = CornerRadius(2f, 2f), style = Stroke(width = 2f))
    drawRoundRect(color, topLeft = Offset(center.x + 2f, cy - h / 2f), size = Size(w, h), cornerRadius = CornerRadius(2f, 2f), style = Stroke(width = 2f))
}

private fun DrawScope.drawMenuIcon(center: Offset, sizePx: Float, color: Color) {
    val cy = center.y - 4f
    val w = sizePx * 0.65f
    drawLine(color, start = Offset(center.x - w / 2f, cy - 6f), end = Offset(center.x + w / 2f, cy - 6f), strokeWidth = 3f)
    drawLine(color, start = Offset(center.x - w / 2f, cy), end = Offset(center.x + w / 2f, cy), strokeWidth = 3f)
    drawLine(color, start = Offset(center.x - w / 2f, cy + 6f), end = Offset(center.x + w / 2f, cy + 6f), strokeWidth = 3f)
}

private fun DrawScope.drawSwapIcon(center: Offset, sizePx: Float, color: Color) {
    val cy = center.y - 4f
    val h = sizePx * 0.42f
    val path1 = Path().apply {
        moveTo(center.x - 5f, cy - h)
        lineTo(center.x - 5f, cy + h)
        lineTo(center.x - 9f, cy + h / 2f)
    }
    val path2 = Path().apply {
        moveTo(center.x + 5f, cy + h)
        lineTo(center.x + 5f, cy - h)
        lineTo(center.x + 9f, cy - h / 2f)
    }
    drawPath(path1, color, style = Stroke(width = 3f))
    drawPath(path2, color, style = Stroke(width = 3f))
}

private fun DrawScope.drawLoadIcon(center: Offset, sizePx: Float, color: Color) {
    val cy = center.y - 3f
    val w = sizePx * 0.65f
    val h = sizePx * 0.65f
    drawRoundRect(color, topLeft = Offset(center.x - w / 2f, cy - h / 2f), size = Size(w, h), cornerRadius = CornerRadius(2f, 2f), style = Stroke(width = 2f))
    val arrow = Path().apply {
        moveTo(center.x - 2f, cy + 3f)
        lineTo(center.x + 2f, cy + 3f)
        lineTo(center.x + 2f, cy)
        lineTo(center.x + 4f, cy)
        lineTo(center.x, cy - 4f)
        lineTo(center.x - 4f, cy)
        lineTo(center.x - 2f, cy)
        close()
    }
    drawPath(arrow, color)
}

private fun DrawScope.drawPadIcon(center: Offset, sizePx: Float, color: Color) {
    val cy = center.y - 3f
    val s = sizePx * 0.22f
    val path = Path().apply {
        moveTo(center.x - s / 2f, cy - s * 1.5f)
        lineTo(center.x + s / 2f, cy - s * 1.5f)
        lineTo(center.x + s / 2f, cy - s / 2f)
        lineTo(center.x + s * 1.5f, cy - s / 2f)
        lineTo(center.x + s * 1.5f, cy + s / 2f)
        lineTo(center.x + s / 2f, cy + s / 2f)
        lineTo(center.x + s / 2f, cy + s * 1.5f)
        lineTo(center.x - s / 2f, cy + s * 1.5f)
        lineTo(center.x - s / 2f, cy + s / 2f)
        lineTo(center.x - s * 1.5f, cy + s / 2f)
        lineTo(center.x - s * 1.5f, cy - s / 2f)
        lineTo(center.x - s / 2f, cy - s / 2f)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawMuteIcon(center: Offset, sizePx: Float, color: Color, isMuted: Boolean) {
    val cy = center.y - 4f
    val w = sizePx * 0.45f
    val path = Path().apply {
        moveTo(center.x - w, cy - w / 2f)
        lineTo(center.x - w / 2f, cy - w / 2f)
        lineTo(center.x + 2f, cy - w)
        lineTo(center.x + 2f, cy + w)
        lineTo(center.x - w / 2f, cy + w / 2f)
        lineTo(center.x - w, cy + w / 2f)
        close()
    }
    drawPath(path, color)
    if (isMuted) {
        drawLine(Color(0xFFC62828), start = Offset(center.x + 4f, cy - w / 2f), end = Offset(center.x + w + 3f, cy + w / 2f), strokeWidth = 3f)
    } else {
        val arc = Rect(center.x + 3f, cy - 6f, center.x + 11f, cy + 6f)
        drawArc(color, startAngle = -60f, sweepAngle = 120f, useCenter = false, topLeft = arc.topLeft, size = arc.size, style = Stroke(width = 2.5f))
    }
}

private fun DrawScope.drawMicIcon(center: Offset, sizePx: Float, color: Color, isMicActive: Boolean) {
    val cy = center.y - 4f
    val w = sizePx * 0.32f
    val h = sizePx * 0.55f
    drawRoundRect(color, topLeft = Offset(center.x - w / 2f, cy - h / 2f - 2f), size = Size(w, h), cornerRadius = CornerRadius(w / 2f, w / 2f), style = Stroke(width = 2.5f))
    drawLine(color, start = Offset(center.x, cy + h / 2f - 2f), end = Offset(center.x, cy + h / 2f + 4f), strokeWidth = 2.5f)
    drawLine(color, start = Offset(center.x - w * 0.8f, cy + h / 2f + 4f), end = Offset(center.x + w * 0.8f, cy + h / 2f + 4f), strokeWidth = 2.5f)
    if (!isMicActive) {
        drawLine(Color(0xFFC62828), start = Offset(center.x - w, cy - h / 2f), end = Offset(center.x + w, cy + h / 2f + 3f), strokeWidth = 3f)
    }
}

private fun DrawScope.drawFpsIcon(center: Offset, sizePx: Float, color: Color, isFpsVisible: Boolean) {
    val cy = center.y - 4f
    val scale = sizePx / 18f
    val path = Path().apply {
        moveTo(center.x + 2f * scale, cy - 8f * scale)
        lineTo(center.x - 7f * scale, cy)
        lineTo(center.x - 1f * scale, cy)
        lineTo(center.x - 3f * scale, cy + 8f * scale)
        lineTo(center.x + 6f * scale, cy - 1f * scale)
        lineTo(center.x + 1f * scale, cy - 1f * scale)
        close()
    }
    drawPath(path, color)
    if (!isFpsVisible) {
        drawLine(Color(0xFFC62828), start = Offset(center.x - 8f * scale, cy - 8f * scale), end = Offset(center.x + 8f * scale, cy + 8f * scale), strokeWidth = 3f)
    }
}

private fun DrawScope.drawRoomIcon(center: Offset, sizePx: Float, color: Color) {
    val cy = center.y - 3f
    val scale = sizePx / 18f
    drawCircle(color, radius = 3.5f * scale, center = Offset(center.x, cy + 4f * scale))
    drawLine(color, start = Offset(center.x, cy + 4f * scale), end = Offset(center.x, cy + 8f * scale), strokeWidth = 2.5f * scale)
    val arc1 = Rect(center.x - 8f * scale, cy - 4f * scale, center.x + 8f * scale, cy + 12f * scale)
    drawArc(color, startAngle = -135f, sweepAngle = 90f, useCenter = false, topLeft = arc1.topLeft, size = arc1.size, style = Stroke(width = 2.5f * scale))
    val arc2 = Rect(center.x - 13f * scale, cy - 9f * scale, center.x + 13f * scale, cy + 17f * scale)
    drawArc(color, startAngle = -135f, sweepAngle = 90f, useCenter = false, topLeft = arc2.topLeft, size = arc2.size, style = Stroke(width = 2.5f * scale))
}
