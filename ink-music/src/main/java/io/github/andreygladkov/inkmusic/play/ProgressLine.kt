package io.github.andreygladkov.inkmusic.play

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import io.github.andreygladkov.ink.eink.InkPixels
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * A thin track with the played part filled, or in the pixel look a row of squares with the played ones grown; only
 * the few pixels that move are redrawn. A tap seeks to its place on the track, and a finger that slides is not a
 * tap: dragging is left out, since the e-ink panel could not follow the finger.
 */
class ProgressLine(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var down: PointF? = null
    private val linePx = (InkStyle.LINE_DP * density).roundToInt().coerceAtLeast(1)
    private val squarePx = (SQUARE_DP * density).roundToInt().coerceAtLeast(1)
    private val isSegmented = InkPixels.isOn
    private val barPx = if (isSegmented) squarePx * 2 else (BAR_DP * density).roundToInt()
    private val paint = Paint().apply {
        isAntiAlias = false
        color = InkStyle.of(context).foreground
    }

    var onSeek: ((Float) -> Unit)? = null

    var fraction = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (drawnStep(clamped) == drawnStep(field)) {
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
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> down = PointF(event.x, event.y)
            MotionEvent.ACTION_UP -> {
                val start = down
                down = null
                if (start != null && hypot(event.x - start.x, event.y - start.y) <= touchSlop) {
                    val track = (width - paddingLeft - paddingRight).coerceAtLeast(1)
                    onSeek?.invoke(((event.x - paddingLeft) / track).coerceIn(0f, 1f))
                    performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> down = null
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDraw(canvas: Canvas) {
        if (isSegmented) drawSquares(canvas) else drawLine(canvas)
    }

    private fun drawLine(canvas: Canvas) {
        val top = paddingTop.toFloat()
        val middle = top + (barPx - linePx) / 2f
        canvas.drawRect(paddingLeft.toFloat(), middle, (width - paddingRight).toFloat(), middle + linePx, paint)
        canvas.drawRect(paddingLeft.toFloat(), top, (paddingLeft + filledPx(fraction)).toFloat(), top + barPx, paint)
    }

    private fun drawSquares(canvas: Canvas) {
        val played = playedSquares(fraction)
        val small = squarePx / 2
        repeat(squareCount()) { index ->
            val left = paddingLeft + index * squarePx * 3
            if (index < played) {
                canvas.drawRect(left.toFloat(), paddingTop.toFloat(), (left + barPx).toFloat(), (paddingTop + barPx).toFloat(), paint)
            } else {
                val squareLeft = left + small
                val squareTop = paddingTop + small
                canvas.drawRect(squareLeft.toFloat(), squareTop.toFloat(), (squareLeft + squarePx).toFloat(), (squareTop + squarePx).toFloat(), paint)
            }
        }
    }

    private fun squareCount() = ((width - paddingLeft - paddingRight - barPx) / (squarePx * 3) + 1).coerceAtLeast(0)

    private fun playedSquares(value: Float) = (squareCount() * value).roundToInt()

    private fun drawnStep(value: Float) = if (isSegmented) playedSquares(value) else filledPx(value)

    private fun filledPx(value: Float) = ((width - paddingLeft - paddingRight) * value).roundToInt()

    companion object {
        const val BAR_DP = 6f
        private const val SQUARE_DP = 2f
    }
}
