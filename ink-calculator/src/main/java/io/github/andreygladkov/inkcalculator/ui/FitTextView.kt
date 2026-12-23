package io.github.andreygladkov.inkcalculator.ui

import android.content.Context
import android.graphics.Paint
import android.text.StaticLayout
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.textWidthAtScale
import io.github.andreygladkov.inkcalculator.calc.DisplayFormat
import io.github.andreygladkov.inkcalculator.calc.OPERATORS

/**
 * Takes the largest of [scales] at which [content] fits on one line, and wraps at the smallest. Of lines that do not
 * fit [roomPx] the last ones are shown, as that is where typing goes on.
 */
class FitTextView(context: Context, private val scales: List<Float>) : InkTextView(context) {
    private val probe = Paint()

    var content = ""
        set(value) {
            field = value
            text = value
            // TextView measures again only when the new text changes its height, which a line that only got longer does not.
            requestLayout()
        }

    var roomPx = Int.MAX_VALUE

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val width = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            probe.set(paint)
            val scale = scales.firstOrNull { textWidthAtScale(content, it, probe) <= width } ?: scales.last()
            if (scale != textScale) textScale = scale
            val shown = lastLines(width)
            if (shown != text.toString()) text = shown
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun lastLines(width: Int): String {
        var shown = content
        var from = 0
        while (true) {
            val layout = layoutOf(shown, width)
            if (layout.lineCount <= 1 || layout.height <= roomPx) return shown
            from = nextNumber(from) ?: return shown
            shown = ELLIPSIS + content.substring(from)
        }
    }

    private fun nextNumber(from: Int): Int? = generateSequence(content.indexOf(' ', from)) { content.indexOf(' ', it + 1) }
        .takeWhile { it >= 0 }.map { it + 1 }.firstOrNull { it <= content.lastIndex && !isOperator(it) }

    /** Unlike the minus of a negative number, an operator is followed by a space or by nothing. */
    private fun isOperator(at: Int) = content[at].toString() in SIGNS && content.getOrElse(at + 1) { ' ' } == ' '

    private fun layoutOf(shown: String, width: Int) = StaticLayout.Builder.obtain(shown, 0, shown.length, paint, width.coerceAtLeast(1))
        .setIncludePad(false)
        .setBreakStrategy(breakStrategy)
        .setHyphenationFrequency(hyphenationFrequency)
        .build()

    private companion object {
        const val ELLIPSIS = "…"
        val SIGNS = OPERATORS.map(DisplayFormat::symbol)
    }
}
