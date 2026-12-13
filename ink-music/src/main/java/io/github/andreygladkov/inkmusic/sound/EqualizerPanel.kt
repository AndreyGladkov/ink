package io.github.andreygladkov.inkmusic.sound

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import io.github.andreygladkov.ink.eink.InkPixels
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/**
 * The bands as meters of square cells, one cell a step, lit from the zero row to the level, in a frame drawn like
 * the pixel look's buttons. A tap in a column above its level raises it a step and one below lowers it: a cell is
 * too small to hit on purpose, and dragging is left out, since the e-ink panel could not follow the finger.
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
    private val line = px(InkStyle.LINE_DP).coerceAtLeast(1)
    private val square = px(SQUARE_DP).coerceAtLeast(1)
    private val gap = px(GAP_DP)
    private val cellHeight = square
    private val cellPitch = square * 2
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
    private val label = Paint().apply {
        isAntiAlias = false
        typeface = InkPixels.face ?: Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        textSize = InkPixels.sizePx(LABEL_DP * density)
    }

    private val labelHeight get() = label.textSize.roundToInt()
    private val columnsLeft get() = paddingLeft + line + gap
    private val columnWidth get() = (width - paddingRight - line - gap - columnsLeft).toFloat() / bandsHz.size
    private val valuesTop get() = paddingTop + line + gap
    private val cellsTop get() = valuesTop + labelHeight + gap
    private val labelsTop get() = cellsTop + rows * cellPitch + gap

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = getDefaultSize(suggestedMinimumWidth, widthMeasureSpec)
        fitLabels(width)
        val height = paddingTop + line + gap + labelHeight + gap + rows * cellPitch + gap + labelHeight + gap + line + paddingBottom
        setMeasuredDimension(width, height)
    }

    /** The face's letters are all a size wide, so the widest label, such as "3.6k", sets the size for a column. */
    private fun fitLabels(width: Int) {
        val column = (width - paddingLeft - paddingRight - 2 * (line + gap)).toFloat() / bandsHz.size.coerceAtLeast(1)
        val longest = (bandsHz.map(::frequencyLabel) + listOf(levelLabel(range.first), levelLabel(range.last))).maxOf { it.length }
        val fitting = column * LABEL_WIDTH_SHARE / longest
        val grid = InkPixels.faceGrid.toFloat()
        label.textSize = minOf(InkPixels.sizePx(LABEL_DP * density), (fitting / grid).toInt().coerceAtLeast(1) * grid)
    }

    override fun onDraw(canvas: Canvas) {
        drawFrame(canvas)
        bandsHz.indices.forEach { drawBand(canvas, it) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (onLevel == null || bandsHz.isEmpty()) return false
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

    private fun drawFrame(canvas: Canvas) {
        val left = paddingLeft.toFloat()
        val top = paddingTop.toFloat()
        val right = (width - paddingRight).toFloat()
        val bottom = (height - paddingBottom).toFloat()
        val b = line.toFloat()
        InkPixels.drawRect(canvas, left, top, right, bottom, b, ink)
        InkPixels.drawRect(canvas, left + b, top + b, right - b, bottom - b, b, paper)
    }

    private fun drawBand(canvas: Canvas, band: Int) {
        val center = columnsLeft + columnWidth * (band + 0.5f)
        val level = levels.getOrElse(band) { 0 }
        drawLabel(canvas, levelLabel(level), center, valuesTop)
        drawLabel(canvas, frequencyLabel(bandsHz[band]), center, labelsTop)
        val cellWidth = ((columnWidth * CELL_WIDTH_SHARE).roundToInt() / square).coerceAtLeast(1) * square
        val left = (center - cellWidth / 2f).roundToInt().toFloat()
        for (row in 0 until rows) {
            val top = (cellsTop + row * cellPitch).toFloat()
            val cellLevel = levelOf(row)
            val isLit = cellLevel == 0 || (cellLevel > 0 && cellLevel <= level) || (cellLevel < 0 && cellLevel >= level)
            if (isLit) {
                canvas.drawRect(left, top, left + cellWidth, top + cellHeight, ink)
            } else {
                val squareLeft = (center - square / 2f).roundToInt().toFloat()
                val squareTop = top + (cellHeight - square) / 2
                canvas.drawRect(squareLeft, squareTop, squareLeft + square, squareTop + square, ink)
            }
        }
    }

    /** Press Start 2P draws its capitals and digits over its whole size above the baseline, with nothing below. */
    private fun drawLabel(canvas: Canvas, text: String, center: Float, top: Int) =
        canvas.drawText(text, center.roundToInt().toFloat(), top + label.textSize, label)

    private fun levelOf(row: Int) = (range.last / Sound.STEP_MB - row) * Sound.STEP_MB

    private fun px(dp: Float) = (dp * density).roundToInt()

    companion object {
        private const val LABEL_DP = 10f
        private const val LABEL_WIDTH_SHARE = 0.9f
        private const val SQUARE_DP = 2f
        private const val GAP_DP = 8f
        private const val CELL_WIDTH_SHARE = 0.6f
        private const val HERTZ_IN_KILOHERTZ = 1000f
        private const val MINUS = '-'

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
