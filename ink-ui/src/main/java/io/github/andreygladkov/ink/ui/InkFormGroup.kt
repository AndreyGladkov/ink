package io.github.andreygladkov.ink.ui

import android.content.Context
import android.widget.LinearLayout

/** Fields of a form shown and hidden together, which [InkScrollPager] still pages one by one. */
class InkFormGroup(context: Context) : LinearLayout(context) {
    init {
        orientation = VERTICAL
    }
}
