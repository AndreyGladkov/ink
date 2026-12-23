package io.github.andreygladkov.ink.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.R
import kotlin.math.roundToInt

/**
 * The floating [center] with the room on either side of it: a tap there turns to what comes before or after, as
 * [step] does, and with nothing left that way a stop sign shows there until [clearStops].
 */
class InkTabRow(
    context: Context,
    private val center: View,
    @StringRes previous: Int,
    @StringRes next: Int,
    private val step: (Int) -> Boolean,
) : LinearLayout(context) {
    private val before = Side(context, -1, previous)
    private val after = Side(context, 1, next)

    constructor(context: Context, tabs: InkTabBar<*>) : this(context, tabs, R.string.tab_prev, R.string.tab_next, tabs::step) {
        tabs.onSelectionChanged = ::clearStops
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val margin = (MARGIN_DP * resources.displayMetrics.density).roundToInt()
        setPadding(0, margin / 2, 0, 0)
        addView(before, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(center, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(after, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
    }

    /** A long name leaves room to tap on either side of it. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val side = (InkButton.MIN_HEIGHT_DP * resources.displayMetrics.density).roundToInt()
        (center as? InkFloatingBar)?.maxWidth = MeasureSpec.getSize(widthMeasureSpec) - 2 * side
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun clearStops() = listOf(before, after).forEach { it.icon = 0 }

    private inner class Side(context: Context, private val by: Int, description: Int) : InkButton(context) {
        override val invertsWhilePressed get() = false

        init {
            contentDescription = context.getString(description)
            isBordered = false
            minHeight = 0
            setOnClickListener { if (!step(by)) icon = R.drawable.ic_stop }
        }
    }

    private companion object {
        const val MARGIN_DP = 12f
    }
}
