package io.github.andreygladkov.inkmusic.sound

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/**
 * The bands as columns of cells, one cell a step, filled from the zero row to the level, in a window drawn like an
 * old computer's. A tap in a column above its level raises it a step and one below lowers it: a cell is too small
 * to hit on purpose, and dragging is left out, since the e-ink panel could not follow the finger.
 */
class EqualizerPanel(context: Context, private val bandsHz: List<Int>, private val range: IntRange) : View(context) {
    var onLevel: ((band: Int, level: Int) -> Unit)? = null

    var levels: List<Int> = List(bandsHz.size) { 0 }
        set(value) {
            if (value == field) return
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val dot = px(DOT_DP)
    private val titleDot = dot * 2
    private val line = px(InkStyle.LINE_DP).coerceAtLeast(1)
    private val gap = px(GAP_DP)
    private val shadow = px(SHADOW_DP)
    private val cellHeight = px(CELL_DP)
    private val cellPitch = cellHeight + px(CELL_GAP_DP)
    private val rows = (range.last - range.first) / Sound.STEP_MB + 1
    private val inkStyle = InkStyle.of(context)
    private val ink = Paint().apply {
        isAntiAlias = false
        color = inkStyle.foreground
    }
    private val paper = Paint().apply {
        isAntiAlias = false
        color = inkStyle.background
    }
    private val dots = Paint().apply {
        isAntiAlias = false
        shader = BitmapShader(checker(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    private val titleBar get() = titleDot * PixelFont.ROWS + gap * 2
    private val window get() = Window(paddingLeft, paddingTop, width - paddingRight - shadow, height - paddingBottom - shadow)
    private val columnsLeft get() = window.left + line + gap
    private val columnWidth get() = (window.right - line - gap - columnsLeft).toFloat() / bandsHz.size
    private val valuesTop get() = window.top + titleBar + gap
    private val cellsTop get() = valuesTop + dot * PixelFont.ROWS + gap
    private val labelsTop get() = cellsTop + rows * cellPitch + gap

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = paddingTop + titleBar + gap + dot * PixelFont.ROWS + gap + rows * cellPitch + gap + dot * PixelFont.ROWS + gap + line + shadow + paddingBottom
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), height)
    }

    override fun onDraw(canvas: Canvas) {
        drawWindow(canvas)
        bandsHz.indices.forEach { drawBand(canvas, it) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (onLevel == null) return false
        if (event.actionMasked == MotionEvent.ACTION_UP && event.y >= valuesTop) {
            val band = ((event.x - columnsLeft) / columnWidth).toInt().coerceIn(0, bandsHz.lastIndex)
            val level = levels.getOrElse(band) { 0 }
            val step = if (event.y < pointOf(band, level).y) Sound.STEP_MB else -Sound.STEP_MB
            onLevel?.invoke(band, (level + step).coerceIn(range))
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    @VisibleForTesting
    fun pointOf(band: Int, level: Int) = PointF(
        columnsLeft + columnWidth * (band + 0.5f),
        cellsTop + (range.last - level).toFloat() / Sound.STEP_MB * cellPitch + cellHeight / 2f,
    )

    private fun drawWindow(canvas: Canvas) {
        val w = window
        canvas.drawRect((w.left + shadow).toFloat(), w.bottom.toFloat(), (w.right + shadow).toFloat(), (w.bottom + shadow).toFloat(), dots)
        canvas.drawRect(w.right.toFloat(), (w.top + shadow).toFloat(), (w.right + shadow).toFloat(), w.bottom.toFloat(), dots)
        canvas.drawRect(w.left.toFloat(), w.top.toFloat(), w.right.toFloat(), w.bottom.toFloat(), ink)
        canvas.drawRect((w.left + line).toFloat(), (w.top + titleBar).toFloat(), (w.right - line).toFloat(), (w.bottom - line).toFloat(), paper)
        PixelFont.draw(canvas, TITLE, (w.left + gap).toFloat(), (w.top + gap).toFloat(), titleDot, paper)
        val square = titleDot * 3
        repeat(3) { index ->
            val right = w.right - gap - index * (square + gap)
            val top = w.top + (titleBar - square) / 2
            canvas.drawRect((right - square).toFloat(), top.toFloat(), right.toFloat(), (top + square).toFloat(), paper)
        }
    }

    private fun drawBand(canvas: Canvas, band: Int) {
        val center = columnsLeft + columnWidth * (band + 0.5f)
        val level = levels.getOrElse(band) { 0 }
        drawCentered(canvas, levelLabel(level), center, valuesTop)
        drawCentered(canvas, frequencyLabel(bandsHz[band]), center, labelsTop)
        val cellWidth = (columnWidth * CELL_WIDTH_SHARE).roundToInt()
        val left = (center - cellWidth / 2f).roundToInt().toFloat()
        for (row in 0 until rows) {
            val top = (cellsTop + row * cellPitch).toFloat()
            val cellLevel = levelOf(row)
            val isLit = cellLevel == 0 || (cellLevel > 0 && cellLevel <= level) || (cellLevel < 0 && cellLevel >= level)
            if (isLit) {
                canvas.drawRect(left, top, left + cellWidth, top + cellHeight, ink)
            } else {
                val dotLeft = (center - dot / 2f).roundToInt().toFloat()
                val dotTop = top + (cellHeight - dot) / 2
                canvas.drawRect(dotLeft, dotTop, dotLeft + dot, dotTop + dot, ink)
            }
        }
    }

    private fun drawCentered(canvas: Canvas, text: String, center: Float, top: Int) =
        PixelFont.draw(canvas, text, (center - PixelFont.width(text, dot) / 2f).roundToInt().toFloat(), top.toFloat(), dot, ink)

    private fun levelOf(row: Int) = (range.last / Sound.STEP_MB - row) * Sound.STEP_MB

    /** A 2×2 checker, the dotted shadow of an old window: pure black and white, which e-ink shows without greys. */
    private fun checker(): Bitmap = createBitmap(2, 2).apply {
        set(0, 0, inkStyle.foreground)
        set(1, 1, inkStyle.foreground)
        set(1, 0, inkStyle.background)
        set(0, 1, inkStyle.background)
    }

    private fun px(dp: Float) = (dp * density).roundToInt()

    private class Window(val left: Int, val top: Int, val right: Int, val bottom: Int)

    companion object {
        private const val TITLE = "EQ"
        private const val DOT_DP = 1.5f
        private const val GAP_DP = 6f
        private const val SHADOW_DP = 5f
        private const val CELL_DP = 3f
        private const val CELL_GAP_DP = 2f
        private const val CELL_WIDTH_SHARE = 0.6f
        private const val HERTZ_IN_KILOHERTZ = 1000f
        private const val MINUS = '−'

        fun frequencyLabel(hz: Int): String {
            if (hz < HERTZ_IN_KILOHERTZ) return hz.toString()
            val tenths = (hz / HERTZ_IN_KILOHERTZ * 10).roundToInt()
            val kilohertz = if (tenths % 10 == 0 || tenths >= 100) "${(tenths / 10f).roundToInt()}" else "${tenths / 10}.${tenths % 10}"
            return "${kilohertz}k"
        }

        fun levelLabel(millibels: Int): String {
            val decibels = (millibels.toFloat() / Sound.STEP_MB).roundToInt()
            return when {
                decibels > 0 -> "+$decibels"
                decibels < 0 -> "$MINUS${-decibels}"
                else -> "0"
            }
        }
    }
}
