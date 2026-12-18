package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

class DottedDrawable(context: Context, private val vertical: Boolean = false) : Drawable() {
    private val dotPx = (DOT_DP * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
    private val paint = Paint().apply {
        isAntiAlias = false
        color = InkStyle.of(context).foreground
    }

    override fun getIntrinsicHeight() = if (vertical) -1 else dotPx

    override fun getIntrinsicWidth() = if (vertical) dotPx else -1

    override fun draw(canvas: Canvas) = if (vertical) canvas.drawDown() else canvas.drawAcross()

    private fun Canvas.drawAcross() {
        val top = bounds.top + (bounds.height() - dotPx) / 2
        var x = bounds.left
        while (x < bounds.right) {
            dot(x, top)
            x += dotPx * SPACING
        }
    }

    private fun Canvas.drawDown() {
        val left = bounds.left + (bounds.width() - dotPx) / 2
        var y = bounds.top
        while (y < bounds.bottom) {
            dot(left, y)
            y += dotPx * SPACING
        }
    }

    private fun Canvas.dot(left: Int, top: Int) =
        drawRect(left.toFloat(), top.toFloat(), (left + dotPx).toFloat(), (top + dotPx).toFloat(), paint)

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    private companion object {
        const val DOT_DP = 1f
        const val SPACING = 3
    }
}
