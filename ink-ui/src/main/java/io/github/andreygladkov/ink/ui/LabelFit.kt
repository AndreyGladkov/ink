package io.github.andreygladkov.ink.ui

import android.graphics.Paint
import android.text.Layout
import android.text.TextPaint
import android.util.TypedValue
import io.github.andreygladkov.ink.eink.StemFit
import kotlin.math.floor

private const val SCALE_STEPS = 20

/**
 * Measured with the typeface the text will be drawn with: StemFit picks a different weight per size, so a width
 * taken at the base size does not scale linearly.
 */
fun InkTextView.textWidthAtScale(text: CharSequence, scale: Float, probe: Paint = Paint(paint)): Float {
    applyScale(probe, scale)
    return probe.measureText(text.toString())
}

/** The largest scale up to [maxScale] at which the text is no wider than [widthPx] with its spans, such as [TabularDigits]. */
internal fun InkTextView.fittedLineScale(widthPx: Int, maxScale: Float): Float {
    val probe = TextPaint(paint)
    return largestScale(maxScale) { scale ->
        applyScale(probe, scale)
        Layout.getDesiredWidth(text, probe) <= widthPx
    }
}

private fun InkTextView.applyScale(probe: Paint, scale: Float) {
    probe.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, style.textSizeSp * scale, resources.displayMetrics)
    probe.typeface = StemFit.typeface(probe.textSize, drawnWeight)
}

fun fittedLabelScale(buttons: Collection<InkButton>, buttonWidthPx: Int, maxScale: Float): Float {
    val probe = Paint(buttons.first().paint)
    fun fits(scale: Float) = buttons.all { it.textWidthAtScale(it.text, scale, probe) <= buttonWidthPx - it.paddingLeft - it.paddingRight }
    return largestScale(maxScale, ::fits)
}

/** The largest scale up to [maxScale] at which all the [buttons] side by side fit [rowWidthPx], each with its padding. */
fun fittedRowScale(buttons: Collection<InkButton>, rowWidthPx: Int, maxScale: Float): Float {
    val probe = Paint(buttons.first().paint)
    fun fits(scale: Float) = buttons.sumOf { it.textWidthAtScale(it.text, scale, probe).toDouble() + it.paddingLeft + it.paddingRight } <= rowWidthPx
    return largestScale(maxScale, ::fits)
}

// Quantized so that rows on different screens land on the same few sizes, each with its own cached StemFit typeface.
private fun largestScale(maxScale: Float, fits: (Float) -> Boolean): Float {
    val largest = floor(maxScale * SCALE_STEPS).toInt()
    val step = (largest downTo 1).firstOrNull { fits(it.toFloat() / SCALE_STEPS) } ?: 1
    return step.toFloat() / SCALE_STEPS
}
