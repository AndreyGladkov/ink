package io.github.andreygladkov.inkchats.chat

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.children
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.BubbleView
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.Link
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.media.BubbleMedia
import kotlin.math.roundToInt

class ChatBubble(context: Context, message: ChatMessage, sender: String?, private val media: View?, footer: View?, onReply: () -> Unit = {}, onLink: (Link) -> Unit = {}, onButton: (MessageButton) -> Unit = {}) : LinearLayout(context) {
    private val bubble = BubbleView(context, borderDp(message)).apply { text = message.body.spanned(onLink) }
    private val buttons = message.buttons.takeIf { it.isNotEmpty() }?.let { MessageButtons(context, it, onButton) }

    init {
        orientation = VERTICAL
        gravity = if (message.isOutgoing) Gravity.END else Gravity.START
        setPadding(dp(SIDE_PADDING_DP), dp(ROW_PADDING_DP), dp(SIDE_PADDING_DP), dp(ROW_PADDING_DP))
        if (sender != null) {
            addView(InkTextView(context).apply {
                text = sender
                isBold = true
                textScale = InkStyle.SECONDARY_SCALE
                setPadding(0, 0, 0, dp(GAP_DP))
            })
        }
        message.reply?.let { reply ->
            addView(InkTextView(context).apply {
                text = context.getString(R.string.reply_line, reply.text)
                textScale = InkStyle.SECONDARY_SCALE
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(REPLY_PADDING_DP), 0, dp(REPLY_PADDING_DP))
                setOnClickListener { onReply() }
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        if (media != null) addView(media, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        if (media == null || message.body.text.isNotEmpty()) {
            addView(bubble, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { if (media != null) topMargin = dp(MEDIA_GAP_DP) })
        }
        buttons?.let { addView(it, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(MEDIA_GAP_DP) }) }
        footer?.let { addView(it, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(GAP_DP) }) }
    }

    var isHighlighted = false
        set(value) {
            field = value
            bubble.isHighlighted = value
            (media as? BubbleMedia)?.isHighlighted = value
            (media as? InkButton)?.isSelected = value
        }

    /** Children with their own tap handling swallow long presses, so each of them forwards it. */
    fun setOnMessageLongClick(action: () -> Unit) {
        val listener = OnLongClickListener {
            action()
            true
        }
        setOnLongClickListener(listener)
        children.forEach { it.setOnLongClickListener(listener) }
        buttons?.setOnButtonLongClick(listener)
        (media as? ViewGroup)?.children?.forEach { it.setOnLongClickListener(listener) }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val max = ((MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight) * MAX_WIDTH_FRACTION).roundToInt()
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED && bubble.maxWidth != max) bubble.maxWidth = max
        (media as? BubbleMedia)?.maxWidthPx = max
        buttons?.layoutParams?.width = max
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val INCOMING_BORDER_DP = 1f
        private const val OUTGOING_BORDER_DP = 2f
        private const val SIDE_PADDING_DP = 8f
        private const val ROW_PADDING_DP = 4f
        private const val REPLY_PADDING_DP = 4f
        private const val GAP_DP = 2f
        private const val MEDIA_GAP_DP = 4f
        private const val MAX_WIDTH_FRACTION = 0.94f

        fun borderDp(message: ChatMessage) = if (message.isOutgoing) OUTGOING_BORDER_DP else INCOMING_BORDER_DP
    }
}
