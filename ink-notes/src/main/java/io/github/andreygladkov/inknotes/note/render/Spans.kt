package io.github.andreygladkov.inknotes.note.render

import android.graphics.Typeface
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import io.github.andreygladkov.ink.eink.StemFit

sealed interface LinkTarget {
    data class Note(val target: String) : LinkTarget
    data class Web(val url: String) : LinkTarget
}

class LinkSpan(val target: LinkTarget)

class TagSpan(val name: String)

/** Drawn by [TextPiece] as whole pixels: the framework's own underline and strike-through come out antialiased on any paint. */
class Underline(val isDotted: Boolean = false)

class Strike

/**
 * One span carries the whole font of a run: the stem-fitted typeface depends on the final size, which nested
 * size and weight spans would apply in an order the layout does not promise.
 */
class FontSpan(private val sizePx: Float, private val weight: Int, private val isItalic: Boolean, private val isMono: Boolean) : MetricAffectingSpan() {
    override fun updateMeasureState(paint: TextPaint) = apply(paint)

    override fun updateDrawState(paint: TextPaint) = apply(paint)

    private fun apply(paint: TextPaint) {
        paint.textSize = sizePx
        paint.isAntiAlias = false
        paint.typeface = when {
            isMono -> Typeface.create(Typeface.MONOSPACE, weight, isItalic)
            isItalic -> Typeface.create(Typeface.DEFAULT, weight, true)
            else -> StemFit.typeface(sizePx, weight)
        }
    }
}
