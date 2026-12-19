package io.github.andreygladkov.ink.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import io.github.andreygladkov.ink.R
import kotlin.math.roundToInt

/**
 * The floating [tabs] with the room on either side of them: a tap there turns to the tab before or after, and with
 * none left that way a stop sign shows there until the tab changes.
 */
class InkTabRow(context: Context, private val tabs: InkTabBar<*>) : LinearLayout(context) {
    private val before = Side(context, -1, R.string.tab_prev)
    private val after = Side(context, 1, R.string.tab_next)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val margin = (MARGIN_DP * resources.displayMetrics.density).roundToInt()
        setPadding(0, margin / 2, 0, 0)
        addView(before, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(tabs, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(after, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        tabs.onSelectionChanged = { listOf(before, after).forEach { it.icon = 0 } }
    }

    private inner class Side(context: Context, private val by: Int, description: Int) : InkButton(context) {
        override val invertsWhilePressed get() = false

        init {
            contentDescription = context.getString(description)
            isBordered = false
            minHeight = 0
            setOnClickListener { if (!tabs.step(by)) icon = R.drawable.ic_stop }
        }
    }

    private companion object {
        const val MARGIN_DP = 12f
    }
}
