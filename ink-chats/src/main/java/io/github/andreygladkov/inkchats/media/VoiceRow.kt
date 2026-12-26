package io.github.andreygladkov.inkchats.media

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.ink.R as InkR

/** A voice message. It says that it plays, but not how far it is: a running clock would redraw the panel every second. */
class VoiceRow(context: Context, private val voice: Media.Document, private val borderDp: Float, onTap: () -> Unit, onSpeed: () -> Unit) : LinearLayout(context), BubbleMedia {
    private val play = InkButton(context).apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        borderDp = this@VoiceRow.borderDp
        iconPosition = InkButton.IconPosition.START
        iconSizeDp = ICON_DP
        setOnClickListener { onTap() }
    }
    private val speed = iconButton(context, 0, context.getString(R.string.voice_speed)).apply { setOnClickListener { onSpeed() } }

    var playback: Playback = Playback.STOPPED
        set(value) {
            field = value
            show()
        }
    override var isHighlighted = false
        set(value) {
            field = value
            play.borderDp = if (value) HIGHLIGHT_DP else borderDp
        }
    override var maxWidthPx = Int.MAX_VALUE

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(play, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(speed)
        show()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = minOf(MeasureSpec.getSize(widthMeasureSpec), maxWidthPx)
        super.onMeasure(if (width > 0) MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY) else widthMeasureSpec, heightMeasureSpec)
    }

    private fun show() {
        play.icon = when {
            playback.isPlaying -> R.drawable.ic_pause
            voice.file.state == FileState.LOADING -> InkR.drawable.ic_stop
            else -> R.drawable.ic_play
        }
        play.text = context.getString(when {
            playback.isPlaying -> R.string.voice_playing
            playback != Playback.STOPPED -> R.string.voice_paused
            voice.file.state == FileState.ABSENT -> R.string.voice_absent
            voice.file.state == FileState.LOADING -> R.string.file_loading
            else -> R.string.voice_ready
        }, lengthLabel(voice.seconds))
        speed.isVisible = playback != Playback.STOPPED
        speed.text = playback.speedLabel
    }

    private companion object {
        const val HIGHLIGHT_DP = 3f
        const val ICON_DP = 24f
    }
}
