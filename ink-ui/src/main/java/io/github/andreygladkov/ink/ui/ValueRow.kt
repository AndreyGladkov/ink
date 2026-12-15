package io.github.andreygladkov.ink.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout

/** A value with the icon buttons that change it at the end of its line. */
fun valueRow(context: Context, value: InkTextView, vararg actions: InkButton) = LinearLayout(context).apply {
    gravity = Gravity.CENTER_VERTICAL
    addView(value, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    actions.forEach(::addView)
}
