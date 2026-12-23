package io.github.andreygladkov.ink.ui

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import io.github.andreygladkov.ink.eink.InkStyle

/**
 * A row whose [title] is cut to [maxTitleLines] lines, so that the details under it always show; [suffix],
 * such as a count, stays whole after the cut. [content] puts the
 * two together, given the title as cut and a way to cut a detail to its one line.
 */
@SuppressLint("ViewConstructor")
open class InkTitledButton(
    context: Context,
    private val title: String,
    private val maxTitleLines: Int,
    private val suffix: String = "",
    private val content: (title: String, oneLine: (String) -> String) -> CharSequence,
) : InkButton(context) {
    private var fittedRoom = 0

    init {
        text = content(title + suffix) { it }
        isBordered = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        if (room > 0 && room != fittedRoom) {
            fittedRoom = room
            text = content(fittedTitle(title, room, maxTitleLines, suffix)) { oneLine(it, room) }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun oneLine(detail: String, room: Int): String {
        val probe = TextPaint(paint)
        textWidthAtScale(detail, InkStyle.SECONDARY_SCALE, probe)
        return TextUtils.ellipsize(detail, probe, room.toFloat(), TextUtils.TruncateAt.END).toString()
    }

    companion object {
        /** A person's name in a list: long enough for most, and the rows stay alike. */
        const val NAME_LINES = 2
    }
}
