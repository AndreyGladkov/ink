package io.github.andreygladkov.ink.ui

import android.annotation.SuppressLint
import android.content.Context
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.TextView

private const val ELLIPSIS = "…"
private const val CUT_STEP = 0.02f

/**
 * [title] cut to [maxLines] lines of [roomPx], with [suffix] kept whole after the cut. A word wider than the room
 * starts on a line of its own: Android would otherwise fill the end of the line before it with a piece of that word.
 */
internal fun TextView.fittedTitle(title: String, roomPx: Int, maxLines: Int, suffix: String = ""): String {
    val broken = if (maxLines == 1) title else title.split(' ').fold("") { line, word ->
        if (line.isEmpty()) word else line + (if (paint.measureText(word) > roomPx) '\n' else ' ') + word
    }
    if (titleLayout(broken + suffix, roomPx).lineCount <= maxLines) return broken + suffix
    val layout = titleLayout(broken, roomPx)
    val lastStart = layout.getLineStart(minOf(maxLines, layout.lineCount) - 1)
    val head = broken.substring(0, lastStart)
    val rest = broken.substring(lastStart).replace('\n', ' ')
    // The line breaker may measure the cut text a little wider than ellipsize did, so the room is narrowed until it fits.
    return generateSequence(roomPx - paint.measureText(suffix)) { it - roomPx * CUT_STEP }.takeWhile { it > 0 }.firstNotNullOfOrNull { room ->
        val last = "${TextUtils.ellipsize(rest, TextPaint(paint), room, TextUtils.TruncateAt.END)}$suffix"
        (head + last).takeIf { cut -> titleLayout(cut, roomPx).let { it.lineCount <= maxLines && it.getLineStart(it.lineCount - 1) == lastStart } }
            ?: (head.trimEnd() + '\n' + last).takeIf { head.isNotEmpty() && titleLayout(it, roomPx).lineCount <= maxLines }
    } ?: (head + ELLIPSIS + suffix)
}

private fun TextView.titleLayout(text: String, roomPx: Int) = StaticLayout.Builder.obtain(text, 0, text.length, paint, roomPx)
    .setBreakStrategy(breakStrategy)
    .setHyphenationFrequency(hyphenationFrequency)
    .build()

/** A name or a number standing on its own, cut to [maxTitleLines] lines between words. */
@SuppressLint("ViewConstructor")
class InkTitleView(context: Context, private val maxTitleLines: Int) : InkTextView(context) {
    /** Stays whole after the title when that is cut, such as a count. */
    var suffix: String = ""
        set(value) {
            if (field == value) return
            field = value
            text = title + value
            requestLayout()
        }

    var title: String = ""
        set(value) {
            if (field == value) return
            field = value
            text = value + suffix
            requestLayout()
        }

    /** Shown instead of the title when that would be cut. */
    var shortTitle: String = ""
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        if (room > 0 && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val whole = fittedTitle(title, room, maxTitleLines, suffix)
            val isCut = whole.replace('\n', ' ') != title + suffix
            val fitted = if (isCut && shortTitle.isNotEmpty()) fittedTitle(shortTitle, room, maxTitleLines, suffix) else whole
            if (fitted != text.toString()) text = fitted
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
