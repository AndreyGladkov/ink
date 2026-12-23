package io.github.andreygladkov.inktasks.ui

import android.content.Context
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.inktasks.R
import kotlin.math.roundToInt

class TaskBox(context: Context) : InkButton(context) {
    init {
        iconSizeDp = SIZE_DP
        isBordered = false
    }

    /** InkButton narrows itself to the icon whenever the icon changes, which would shift the title beside a ticked box. */
    fun show(title: String, isDone: Boolean) {
        icon = if (isDone) R.drawable.ic_check_box else R.drawable.ic_check_box_outline
        minWidth = (MIN_HEIGHT_DP * resources.displayMetrics.density).roundToInt()
        contentDescription = context.getString(if (isDone) R.string.uncheck else R.string.check, title)
    }

    private companion object {
        const val SIZE_DP = 28f
    }
}
