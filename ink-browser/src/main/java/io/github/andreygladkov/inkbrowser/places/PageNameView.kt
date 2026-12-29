package io.github.andreygladkov.inkbrowser.places

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkTextView
import kotlin.math.roundToInt

/** A name over its [detail], such as a page's title over its site, in bold for the tab being read. */
@SuppressLint("ViewConstructor")
class PageNameView(context: Context, title: String, detail: String, isChosen: Boolean = false) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        val padding = (PADDING_DP * resources.displayMetrics.density).roundToInt()
        setPadding(0, padding, 0, padding)
        addView(line(title).apply { isBold = isChosen })
        addView(line(detail).apply { textScale = InkStyle.SECONDARY_SCALE })
        contentDescription = title
        this.isSelected = isChosen
    }

    private fun line(text: String) = InkTextView(context).apply {
        this.text = text
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private companion object {
        const val PADDING_DP = 8f
    }
}
