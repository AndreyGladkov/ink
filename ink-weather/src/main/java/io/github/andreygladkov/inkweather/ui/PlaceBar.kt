package io.github.andreygladkov.inkweather.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.Space
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkweather.R

class PlaceBar(context: Context, onPrev: () -> Unit, onNext: () -> Unit) : LinearLayout(context) {
    private val prev = iconButton(context, R.drawable.ic_chevron_left, context.getString(R.string.prev_place)).apply { setOnClickListener { onPrev() } }
    private val next = iconButton(context, R.drawable.ic_chevron_right, context.getString(R.string.next_place)).apply { setOnClickListener { onNext() } }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(prev)
        addView(Space(context), LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(next)
    }

    fun show(index: Int, count: Int) {
        visibility = if (count > 1) VISIBLE else GONE
        prev.visibility = if (index > 0) VISIBLE else INVISIBLE
        next.visibility = if (index < count - 1) VISIBLE else INVISIBLE
    }
}
