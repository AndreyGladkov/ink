package io.github.andreygladkov.inkchats.media

import android.content.Context
import android.text.TextUtils
import android.text.format.Formatter
import android.view.Gravity
import android.widget.LinearLayout
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.ink.R as InkR
import io.github.andreygladkov.inkchats.R

/** A file in a message: tapped it is downloaded, tapped again stopped, and once here it opens or is saved to Downloads. */
class DocumentRow(context: Context, private val document: Media.Document, canSave: Boolean, private val borderDp: Float, onTap: () -> Unit, onSave: (InkButton) -> Unit) : LinearLayout(context), BubbleMedia {
    private val open = InkButton(context).apply {
        text = "${title()}\n${status()}"
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        borderDp = this@DocumentRow.borderDp
        icon = when (document.file.state) {
            FileState.ABSENT -> R.drawable.ic_download
            FileState.LOADING -> InkR.drawable.ic_stop
            FileState.READY -> R.drawable.ic_open
        }
        iconPosition = InkButton.IconPosition.START
        iconSizeDp = ICON_DP
        maxLines = MAX_LINES
        ellipsize = TextUtils.TruncateAt.END
        setOnClickListener { onTap() }
    }
    override var isHighlighted = false
        set(value) {
            field = value
            open.borderDp = if (value) HIGHLIGHT_DP else borderDp
        }
    override var maxWidthPx = Int.MAX_VALUE

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(open, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        if (document.file.state == FileState.READY && canSave) {
            addView(iconButton(context, R.drawable.ic_download, context.getString(R.string.file_save)).apply { setOnClickListener { onSave(this) } })
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = minOf(MeasureSpec.getSize(widthMeasureSpec), maxWidthPx)
        super.onMeasure(if (width > 0) MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY) else widthMeasureSpec, heightMeasureSpec)
    }

    private fun title(): String = document.name.ifEmpty {
        context.getString(when (document.kind) {
            DocumentKind.FILE -> R.string.file_file
            DocumentKind.VIDEO -> R.string.file_video
            DocumentKind.VIDEO_NOTE -> R.string.file_video_note
            DocumentKind.ANIMATION -> R.string.file_animation
            DocumentKind.AUDIO -> R.string.file_audio
            DocumentKind.VOICE -> R.string.file_voice
        })
    }

    private fun status(): String {
        val length = if (document.seconds > 0) "${lengthLabel(document.seconds)}, " else ""
        val size = Formatter.formatShortFileSize(context, document.file.size)
        return length + context.getString(when (document.file.state) {
            FileState.ABSENT -> R.string.file_absent
            FileState.LOADING -> R.string.file_loading
            FileState.READY -> R.string.file_ready
        }, size)
    }

    private companion object {
        const val HIGHLIGHT_DP = 3f
        const val ICON_DP = 24f
        const val MAX_LINES = 4
    }
}
