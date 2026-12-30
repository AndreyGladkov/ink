package io.github.andreygladkov.inkchats.media

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.ui.InkTextView

/** The sticker's emoji stands in its place until the picture has come, and stays when it cannot be drawn. */
class StickerPreview(context: Context, sticker: Media.Sticker) : FrameLayout(context), BubbleMedia {
    private val emoji = InkTextView(context).apply {
        text = sticker.emoji
        textScale = EMOJI_SCALE
        gravity = Gravity.CENTER
    }
    private val picture = PhotoPreview(context, sticker, MAX_HEIGHT_DP, isFramed = false) { emoji.isVisible = false }

    init {
        addView(picture, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(emoji, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override var isHighlighted by picture::isHighlighted
    override var maxWidthPx by picture::maxWidthPx

    private companion object {
        const val MAX_HEIGHT_DP = 128f
        const val EMOJI_SCALE = 2.5f
    }
}
