package io.github.andreygladkov.inkmusic.play

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/**
 * A thin track with the played part filled; only the few pixels that move are redrawn each second. A tap seeks to
 * its place on the track: dragging is left out, since the e-ink panel could not follow the finger.
 */
class ProgressLine(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val linePx = (InkStyle.LINE_DP * density).roundToInt().coerceAtLeast(1)
    private val barPx = (BAR_DP * density).roundToInt()
    private val paint = Paint().apply {
        isAntiAlias = false
        color = InkStyle.of(context).foreground
    }

    var onSeek: ((Float) -> Unit)? = null

    var fraction = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (filledPx(clamped) == filledPx(field)) {
                field = clamped
                return
            }
            field = clamped
            invalidate()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), barPx + paddingTop + paddingBottom)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (onSeek == null) return false
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val track = (width - paddingLeft - paddingRight).coerceAtLeast(1)
            onSeek?.invoke(((event.x - paddingLeft) / track).coerceIn(0f, 1f))
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDraw(canvas: Canvas) {
        val top = paddingTop.toFloat()
        val middle = top + (barPx - linePx) / 2f
        canvas.drawRect(paddingLeft.toFloat(), middle, (width - paddingRight).toFloat(), middle + linePx, paint)
        canvas.drawRect(paddingLeft.toFloat(), top, (paddingLeft + filledPx(fraction)).toFloat(), top + barPx, paint)
    }

    private fun filledPx(value: Float) = ((width - paddingLeft - paddingRight) * value).roundToInt()

    companion object {
        const val BAR_DP = 6f
    }
}
