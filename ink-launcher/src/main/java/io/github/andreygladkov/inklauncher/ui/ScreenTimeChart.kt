package io.github.andreygladkov.inklauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.eink.StemFit
import io.github.andreygladkov.inklauncher.screentime.DayUsage
import io.github.andreygladkov.inklauncher.screentime.ScreenTimeText
import io.github.andreygladkov.inklauncher.screentime.TimeKind
import io.github.andreygladkov.inklauncher.screentime.TimeScale
import kotlin.math.roundToInt

/** Days side by side, oldest first, each a group of columns, one for every kind of time shown. */
class ScreenTimeChart(context: Context) : View(context) {
    data class Day(val label: String, val isToday: Boolean, val usage: DayUsage)

    private val look = InkStyle.of(context)
    private val density = resources.displayMetrics.density
    private val borderPx = (InkStyle.LINE_DP * density).roundToInt().coerceAtLeast(1)
    private val gapPx = (GAP_DP * density).roundToInt()
    private val fill = Paint().apply { isAntiAlias = false }
    private val text = TextPaint().apply {
        isAntiAlias = false
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, look.textSizeSp * InkStyle.SECONDARY_SCALE, resources.displayMetrics)
        typeface = StemFit.typeface(textSize, look.weight)
        color = look.foreground
    }
    private val bold = TextPaint(text).apply { typeface = StemFit.typeface(textSize, maxOf(look.weight, InkStyle.BOLD_WEIGHT)) }

    var days: List<Day> = emptyList()
        private set
    var kinds: List<TimeKind> = emptyList()
        private set
    var scale = TimeScale.of(0)
        private set

    fun show(days: List<Day>, kinds: List<TimeKind>) {
        if (days == this.days && kinds == this.kinds) return
        this.days = days
        this.kinds = kinds
        scale = TimeScale.of(days.maxOfOrNull { day -> kinds.maxOfOrNull { it.of(day.usage) } ?: 0 } ?: 0)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val isShort = resources.configuration.screenHeightDp < SHORT_SCREEN_DP
        val wanted = ((if (isShort) SHORT_HEIGHT_DP else HEIGHT_DP) * density).roundToInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(wanted, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        if (days.isEmpty() || kinds.isEmpty()) return
        val line = text.descent() - text.ascent()
        val labels = (1..scale.lines).map { scale.label(context, it) }
        val plotLeft = (labels.maxOf(text::measureText) + gapPx).roundToInt().toFloat()
        val plotTop = (line / 2).roundToInt().toFloat()
        val baseline = (height - line - gapPx).roundToInt().toFloat()
        drawGrid(canvas, labels, plotLeft, plotTop, baseline)
        val groupWidth = (width - plotLeft) / days.size
        days.forEachIndexed { index, day ->
            val groupLeft = plotLeft + groupWidth * index
            drawGroup(canvas, day.usage, groupLeft + gapPx / 2f, groupLeft + groupWidth - gapPx / 2f, plotTop, baseline)
            val paint = if (day.isToday) bold else text
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(day.label, groupLeft + groupWidth / 2, (height - text.descent()).roundToInt().toFloat(), paint)
        }
        fill.color = look.foreground
        canvas.drawRect(plotLeft, baseline, width.toFloat(), baseline + borderPx, fill)
    }

    private fun drawGrid(canvas: Canvas, labels: List<String>, plotLeft: Float, plotTop: Float, baseline: Float) {
        fill.color = look.foreground
        text.textAlign = Paint.Align.LEFT
        labels.forEachIndexed { index, label ->
            val y = (baseline - (baseline - plotTop) * (index + 1) / scale.lines).roundToInt().toFloat()
            var x = plotLeft
            while (x < width) {
                canvas.drawRect(x, y, x + borderPx, y + borderPx, fill)
                x += borderPx * DOT_STEP_BORDERS
            }
            canvas.drawText(label, 0f, (y - (text.ascent() + text.descent()) / 2).roundToInt().toFloat(), text)
        }
    }

    /** A column for a few minutes is still a sliver, so a short day does not look empty; under a minute reads as none. */
    private fun drawGroup(canvas: Canvas, usage: DayUsage, left: Float, right: Float, top: Float, baseline: Float) {
        val columnWidth = ((right - left) / kinds.size).roundToInt()
        if (columnWidth <= borderPx) return
        kinds.forEachIndexed { index, kind ->
            val millis = kind.of(usage)
            if (millis < ScreenTimeText.MINUTE_MS) return@forEachIndexed
            val height = ((baseline - top) * millis / scale.topMs).roundToInt().coerceAtLeast(MIN_BORDERS * borderPx)
            val columnLeft = (left + columnWidth * index).roundToInt().toFloat()
            canvas.drawTimeBar(columnLeft, baseline - height, columnLeft + columnWidth - borderPx, baseline, kind, borderPx, look.foreground, look.background, fill)
        }
    }

    private companion object {
        const val HEIGHT_DP = 180f
        const val SHORT_HEIGHT_DP = 128f
        const val SHORT_SCREEN_DP = 600
        const val GAP_DP = 6f
        const val DOT_STEP_BORDERS = 3
        const val MIN_BORDERS = 3
    }
}
