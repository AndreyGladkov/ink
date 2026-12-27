package io.github.andreygladkov.inkchats.chat

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.DottedDrawable
import io.github.andreygladkov.ink.ui.InkButton
import kotlin.math.roundToInt

/** The buttons of a message in one frame, as a frame around each of them would outweigh the message. */
@SuppressLint("ViewConstructor")
class MessageButtons(context: Context, rows: List<List<MessageButton>>, private val onTap: (MessageButton) -> Unit) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val style = InkStyle.of(context)
    private val borderPx = (BORDER_DP * density).roundToInt().coerceAtLeast(1)
    private val fill = Paint().apply { isAntiAlias = false }
    private val buttons = mutableListOf<InkButton>()

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
        setPadding(borderPx, borderPx, borderPx, borderPx)
        dividerDrawable = DottedDrawable(context)
        showDividers = SHOW_DIVIDER_MIDDLE
        rows.forEach { addView(row(it), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)) }
    }

    private fun row(row: List<MessageButton>) = LinearLayout(context).apply {
        dividerDrawable = DottedDrawable(context, vertical = true)
        showDividers = SHOW_DIVIDER_MIDDLE
        row.forEach { addView(button(it), LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)) }
    }

    private fun button(button: MessageButton) = InkButton(context).apply {
        text = button.text
        isBordered = false
        maxLines = MAX_LINES
        ellipsize = TextUtils.TruncateAt.END
        setOnClickListener { onTap(button) }
    }.also(buttons::add)

    fun setOnButtonLongClick(listener: OnLongClickListener) = buttons.forEach { it.setOnLongClickListener(listener) }

    override fun onDraw(canvas: Canvas) {
        val radius = style.cornerRadiusDp * density
        val border = borderPx.toFloat()
        val inner = (radius - border).coerceAtLeast(0f)
        fill.color = style.foreground
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fill)
        fill.color = style.background
        canvas.drawRoundRect(border, border, width - border, height - border, inner, inner, fill)
        super.onDraw(canvas)
    }

    private companion object {
        const val BORDER_DP = 1f
        const val MAX_LINES = 2
    }
}
