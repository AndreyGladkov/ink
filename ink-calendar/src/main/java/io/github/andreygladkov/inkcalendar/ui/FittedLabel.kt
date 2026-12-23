package io.github.andreygladkov.inkcalendar.ui

import android.content.Context
import io.github.andreygladkov.ink.ui.InkTextView

/** One line that shows the first of its [wordings] to fit, or the last of them cut short. */
class FittedLabel(context: Context) : InkTextView(context) {
    var wordings: List<String> = emptyList()
        set(value) {
            field = value
            text = value.firstOrNull()
            // A TextView of a fixed width skips the measuring when only its text changes.
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        if (room > 0 && wordings.isNotEmpty()) {
            val fitting = wordings.firstOrNull { paint.measureText(it) <= room } ?: wordings.last()
            if (fitting != text.toString()) text = fitting
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
