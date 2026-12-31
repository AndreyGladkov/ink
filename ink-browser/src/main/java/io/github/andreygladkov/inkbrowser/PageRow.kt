package io.github.andreygladkov.inkbrowser

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPageNumber
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.ink.R as InkR

/** The row under the page: [start], the page buttons with the page's number between them, which opens the settings, [end]. Holding a button jumps to that end. */
@SuppressLint("ViewConstructor")
class PageRow(context: Context, start: View, end: View, onSettings: () -> Unit, onStop: () -> Unit, private val onTurn: (Int) -> Unit, private val onJump: (Boolean) -> Unit) : LinearLayout(context) {
    private val previous = pageButton(InkR.drawable.ic_page_up, InkR.string.page_prev, -1)
    private val next = pageButton(InkR.drawable.ic_page_down, InkR.string.page_next, 1)
    private val stop = iconButton(context, InkR.drawable.ic_close, context.getString(R.string.stop)).apply {
        isVisible = false
        setOnClickListener { onStop() }
    }
    private val number = InkPageNumber(context, InkR.drawable.ic_settings, context.getString(InkR.string.settings), onSettings).apply { fittedScale = InkStyle.SECONDARY_SCALE }
    private val message = InkTextView(context).apply {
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
        addView(FrameLayout(context).apply {
            addView(number, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
            addView(message, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(next)
        addView(stop)
        addView(end)
    }

    /** While the site [opening] is on its way its name takes the place of the page buttons, as the page before it still looks untouched. A lock by the number tells whether the connection [isSecure], and is left out where there is none. */
    fun show(position: PagePosition?, isLoading: Boolean, opening: String?, problem: String?, isSecure: Boolean? = null) {
        val text = when {
            problem != null -> problem
            opening != null -> context.getString(R.string.opening, opening)
            position == null && isLoading -> context.getString(R.string.loading)
            else -> ""
        }
        if (message.text.toString() != text) message.text = text
        message.isVisible = text.isNotEmpty()
        number.isVisible = text.isEmpty()
        number.show(if (position != null && position.pages > 1) context.getString(InkR.string.page_of, position.page, position.pages) else "", lockOf(isSecure))
        number.contentDescription = listOfNotNull(context.getString(InkR.string.settings), isSecure?.let { context.getString(if (it) R.string.connection_secure else R.string.connection_insecure) }).joinToString()
        val isOpening = problem == null && opening != null
        stop.isVisible = isOpening
        previous.visibility = if (isOpening) GONE else if (position != null && !position.atStart) VISIBLE else INVISIBLE
        next.visibility = if (isOpening) GONE else if (position != null && !position.atEnd) VISIBLE else INVISIBLE
    }

    private fun lockOf(isSecure: Boolean?) = when (isSecure) {
        null -> 0
        true -> R.drawable.ic_lock
        false -> R.drawable.ic_lock_open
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

    companion object {
        const val ICON_DP = 32f
    }
}
