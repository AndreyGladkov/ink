package io.github.andreygladkov.ink.ui

import android.annotation.SuppressLint
import android.content.Context
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import io.github.andreygladkov.ink.eink.InkStyle

/**
 * A row whose [title] is cut to [maxTitleLines] lines, so that the details under it always show. [content] puts the
 * two together, given the title as cut and a way to cut a detail to its one line.
 */
@SuppressLint("ViewConstructor")
open class InkTitledButton(
    context: Context,
    private val title: String,
    private val maxTitleLines: Int,
    private val content: (title: String, oneLine: (String) -> String) -> CharSequence,
) : InkButton(context) {
    private var fittedRoom = 0

    init {
        text = content(title) { it }
        isBordered = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        if (room > 0 && room != fittedRoom) {
            fittedRoom = room
            text = content(fittedTitle(room)) { oneLine(it, room) }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun fittedTitle(room: Int): String {
        val layout = StaticLayout.Builder.obtain(title, 0, title.length, paint, room)
            .setBreakStrategy(breakStrategy)
            .setHyphenationFrequency(hyphenationFrequency)
            .setMaxLines(maxTitleLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        val last = layout.lineCount - 1
        if (last < 0 || layout.getEllipsisCount(last) == 0) return title
        return title.substring(0, layout.getLineStart(last) + layout.getEllipsisStart(last)).trimEnd() + ELLIPSIS
    }

    private fun oneLine(detail: String, room: Int): String {
        val probe = TextPaint(paint)
        textWidthAtScale(detail, InkStyle.SECONDARY_SCALE, probe)
        return TextUtils.ellipsize(detail, probe, room.toFloat(), TextUtils.TruncateAt.END).toString()
    }

    private companion object {
        const val ELLIPSIS = "…"
    }
}
