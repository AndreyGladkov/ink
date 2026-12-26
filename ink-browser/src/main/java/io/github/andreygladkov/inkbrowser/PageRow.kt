package io.github.andreygladkov.inkbrowser

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.ink.R as InkR

/** The row under the page: [start], the page buttons with the page's number between them, [end]. Holding a button jumps to that end. */
@SuppressLint("ViewConstructor")
class PageRow(context: Context, start: View, end: View, onStop: () -> Unit, private val onTurn: (Int) -> Unit, private val onJump: (Boolean) -> Unit) : LinearLayout(context) {
    private val previous = pageButton(InkR.drawable.ic_page_up, InkR.string.page_prev, -1)
    private val next = pageButton(InkR.drawable.ic_page_down, InkR.string.page_next, 1)
    private val stop = iconButton(context, InkR.drawable.ic_close, context.getString(R.string.stop)).apply {
        isVisible = false
        setOnClickListener { onStop() }
    }
    private val label = InkTextView(context).apply {
        gravity = Gravity.CENTER
        textScale = InkStyle.SECONDARY_SCALE
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(start)
        addView(previous)
        addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(next)
        addView(stop)
        addView(end)
    }

    /** While the site [opening] is on its way its name takes the place of the page buttons, as the page before it still looks untouched. */
    fun show(position: PagePosition?, isLoading: Boolean, opening: String?, problem: String?) {
        val text = when {
            problem != null -> problem
            opening != null -> context.getString(R.string.opening, opening)
            position != null && position.pages > 1 -> context.getString(InkR.string.page_of, position.page, position.pages)
            position == null && isLoading -> context.getString(R.string.loading)
            else -> ""
        }
        if (label.text.toString() != text) label.text = text
        val isOpening = problem == null && opening != null
        stop.isVisible = isOpening
        previous.visibility = if (isOpening) GONE else if (position != null && !position.atStart) VISIBLE else INVISIBLE
        next.visibility = if (isOpening) GONE else if (position != null && !position.atEnd) VISIBLE else INVISIBLE
    }

    private fun pageButton(icon: Int, description: Int, by: Int): InkButton = iconButton(context, icon, context.getString(description)).apply {
        iconSizeDp = ICON_DP
        minWidth = minHeight
        visibility = INVISIBLE
        setOnClickListener { onTurn(by) }
        setOnLongClickListener {
            onJump(by > 0)
            true
        }
    }

    private companion object {
        const val ICON_DP = 32f
    }
}
