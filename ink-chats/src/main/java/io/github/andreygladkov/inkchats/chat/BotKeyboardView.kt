package io.github.andreygladkov.inkchats.chat

import android.annotation.SuppressLint
import android.content.Context
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkchats.R
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

/** The buttons of a [BotKeyboard], a few rows at a time, so that the chat above keeps most of the screen. */
@SuppressLint("ViewConstructor")
class BotKeyboardView(context: Context, private val onTap: (MessageButton) -> Unit) : LinearLayout(context) {
    private val frame = FrameLayout(context)
    private val up = iconButton(context, InkR.drawable.ic_page_up, context.getString(R.string.bot_buttons_before)).apply { setOnClickListener { turn(-ROWS) } }
    private val down = iconButton(context, InkR.drawable.ic_page_down, context.getString(R.string.bot_buttons_after)).apply { setOnClickListener { turn(ROWS) } }
    private val arrows = LinearLayout(context).apply {
        orientation = VERTICAL
        addView(up, LayoutParams(LayoutParams.WRAP_CONTENT, 0, 1f))
        addView(down, LayoutParams(LayoutParams.WRAP_CONTENT, 0, 1f))
    }
    private var first = 0

    var rows: List<List<MessageButton>> = emptyList()
        set(value) {
            if (value == field) return
            field = value
            first = 0
            show()
        }

    init {
        orientation = HORIZONTAL
        val gap = (GAP_DP * resources.displayMetrics.density).roundToInt()
        setPadding(gap, gap, gap, 0)
        addView(frame, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(arrows, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }

    private fun turn(by: Int) {
        first = (first + by).coerceIn(0, rows.size - ROWS)
        show()
    }

    private fun show() {
        frame.removeAllViews()
        frame.addView(MessageButtons(context, rows.drop(first).take(ROWS), onTap))
        arrows.isVisible = rows.size > ROWS
        up.isInvisible = first == 0
        down.isInvisible = first + ROWS >= rows.size
    }

    private companion object {
        const val ROWS = 3
        const val GAP_DP = 8f
    }
}
