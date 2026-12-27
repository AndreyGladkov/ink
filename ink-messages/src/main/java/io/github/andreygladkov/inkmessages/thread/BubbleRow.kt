package io.github.andreygladkov.inkmessages.thread

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import io.github.andreygladkov.ink.ui.BubbleView
import kotlin.math.roundToInt

/** A message: its pictures and attachment buttons first, then the text bubble, then an optional footer. */
class BubbleRow(context: Context, isOutgoing: Boolean, body: CharSequence, footer: View?, private val attachments: List<View> = emptyList()) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val bubble = BubbleView(context, borderDp(isOutgoing)).apply { text = body }
    private val images = attachments.filterIsInstance<MmsImageView>()

    var isHighlighted = false
        set(value) {
            field = value
            bubble.isHighlighted = value
            images.forEach { it.isHighlighted = value }
        }

    /** Children with their own tap handling swallow long presses, so each of them forwards it. */
    fun setOnMessageLongClick(action: () -> Unit) {
        val listener = OnLongClickListener {
            action()
            true
        }
        setOnLongClickListener(listener)
        bubble.setOnLongClickListener(listener)
        attachments.forEach { it.setOnLongClickListener(listener) }
    }

    init {
        orientation = VERTICAL
        gravity = if (isOutgoing) Gravity.END else Gravity.START
        val horizontal = (SIDE_PADDING_DP * density).roundToInt()
        val vertical = (ROW_PADDING_DP * density).roundToInt()
        setPadding(horizontal, vertical, horizontal, vertical)
        attachments.forEachIndexed { index, view ->
            val gap = if (index > 0) (ATTACHMENT_GAP_DP * density).roundToInt() else 0
            addView(view, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = gap })
        }
        if (body.isNotEmpty() || attachments.isEmpty()) {
            val gap = if (attachments.isNotEmpty()) (ATTACHMENT_GAP_DP * density).roundToInt() else 0
            addView(bubble, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = gap })
        }
        if (footer != null) {
            addView(footer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (FOOTER_GAP_DP * density).roundToInt() })
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val max = (available * MAX_WIDTH_FRACTION).roundToInt()
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            if (bubble.maxWidth != max) bubble.maxWidth = max
            images.forEach { it.maxWidthPx = max }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    companion object {
        const val SIDE_PADDING_DP = 8f
        private const val INCOMING_BORDER_DP = 1f
        private const val OUTGOING_BORDER_DP = 2f
        private const val ATTACHMENT_GAP_DP = 4f
        private const val ROW_PADDING_DP = 4f
        private const val FOOTER_GAP_DP = 2f
        private const val MAX_WIDTH_FRACTION = 0.94f

        fun borderDp(isOutgoing: Boolean) = if (isOutgoing) OUTGOING_BORDER_DP else INCOMING_BORDER_DP
    }
}
