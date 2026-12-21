package io.github.andreygladkov.ink.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import kotlin.math.ceil

/**
 * Gives every digit the same width, so a running time does not shift as its digits change. The "tnum" feature
 * is not enough: Golos Text, the system font on the Hisense A9, maps it to digits that still differ in width
 * (580 to 620 units), so each digit is drawn centred in a cell as wide as the widest digit instead.
 */
object TabularDigits {
    private const val DIGITS = "0123456789"

    private data class Key(val typeface: Typeface?, val textSize: Float, val variation: String?, val features: String?)
    private val cells = HashMap<Key, Int>()

    fun apply(text: CharSequence): CharSequence {
        if (text.none { it in DIGITS }) return text
        return SpannableString(text).apply {
            text.forEachIndexed { index, char ->
                if (char in DIGITS) setSpan(DigitSpan(), index, index + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private fun cellWidth(paint: Paint): Int = synchronized(cells) {
        cells.getOrPut(Key(paint.typeface, paint.textSize, paint.fontVariationSettings, paint.fontFeatureSettings)) {
            ceil(DIGITS.maxOf { paint.measureText(it.toString()) }).toInt()
        }
    }

    private class DigitSpan : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
            fm?.let(paint::getFontMetricsInt)
            return cellWidth(paint)
        }

        override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
            val offset = (cellWidth(paint) - paint.measureText(text, start, end)) / 2
            canvas.drawText(text, start, end, x + offset, y.toFloat(), paint)
        }
    }
}
