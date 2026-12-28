package me.magnum.melonds.ui.common.componentbuilders

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.layout.LayoutComponent
import me.magnum.melonds.ui.common.LayoutComponentViewBuilder

private class CapsuleTextDrawable(private val label: String) : Drawable() {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#2B2B30")
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111114")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        if (width <= 0f || height <= 0f) return

        val rx = height / 2f
        val ry = height / 2f

        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, height,
            Color.parseColor("#999A9AA0"),
            Color.parseColor("#9968686E"),
            Shader.TileMode.CLAMP
        )

        val rect = RectF(bounds.left + 2f, bounds.top + 2f, bounds.right - 2f, bounds.bottom - 2f)
        canvas.drawRoundRect(rect, rx, ry, fillPaint)
        canvas.drawRoundRect(rect, rx, ry, borderPaint)

        textPaint.textSize = height * 0.45f
        val fontMetrics = textPaint.fontMetrics
        val textY = bounds.centerY() - (fontMetrics.descent + fontMetrics.ascent) / 2f
        canvas.drawText(label, bounds.centerX().toFloat(), textY, textPaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        borderPaint.alpha = alpha
        textPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        borderPaint.colorFilter = colorFilter
        textPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

class SingleButtonLayoutComponentViewBuilder(private val layoutComponent: LayoutComponent) : LayoutComponentViewBuilder() {
    override fun build(context: Context): View {
        return ImageView(context).apply {
            when (layoutComponent) {
                LayoutComponent.BUTTON_SELECT -> setImageDrawable(CapsuleTextDrawable("SELECT"))
                LayoutComponent.BUTTON_START -> setImageDrawable(CapsuleTextDrawable("START"))
                else -> setImageResource(getInputDrawable())
            }
        }
    }

    override fun getAspectRatio(): Float {
        return when (layoutComponent) {
            LayoutComponent.BUTTON_SELECT, LayoutComponent.BUTTON_START -> 2.5f
            else -> 1f
        }
    }

    private fun getInputDrawable(): Int {
        return when (layoutComponent) {
            LayoutComponent.BUTTON_A -> R.drawable.button_a
            LayoutComponent.BUTTON_B -> R.drawable.button_b
            LayoutComponent.BUTTON_X -> R.drawable.button_x
            LayoutComponent.BUTTON_Y -> R.drawable.button_y
            LayoutComponent.BUTTON_L -> R.drawable.button_l
            LayoutComponent.BUTTON_R -> R.drawable.button_r
            LayoutComponent.BUTTON_START -> R.drawable.button_start
            LayoutComponent.BUTTON_SELECT -> R.drawable.button_select
            LayoutComponent.BUTTON_HINGE -> R.drawable.button_toggle_lid
            LayoutComponent.BUTTON_PAUSE -> R.drawable.button_pause
            LayoutComponent.BUTTON_FAST_FORWARD_TOGGLE -> R.drawable.button_fast_forward
            LayoutComponent.BUTTON_TOGGLE_SOFT_INPUT -> R.drawable.ic_touch_enabled
            LayoutComponent.BUTTON_RESET -> R.drawable.button_reset
            LayoutComponent.BUTTON_SWAP_SCREENS -> R.drawable.button_swap_screens
            LayoutComponent.BUTTON_QUICK_SAVE -> R.drawable.button_quick_save
            LayoutComponent.BUTTON_QUICK_LOAD -> R.drawable.button_quick_load
            LayoutComponent.BUTTON_REWIND -> R.drawable.button_rewind
            LayoutComponent.BUTTON_MICROPHONE_TOGGLE -> R.drawable.button_microphone
            else -> -1
        }
    }
}
