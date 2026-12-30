package io.github.andreygladkov.ink.ui

import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import io.github.andreygladkov.ink.R
import java.time.LocalDate
import java.time.YearMonth

/** A month at a time with arrows instead of a scrolling picker, which would leave a trail of redraws on e-ink. */
class DateInput(context: Context, private val selected: LocalDate?, private val today: LocalDate, state: Bundle? = null) : LinearLayout(context) {
    private val locale get() = resources.configuration.locales[0]
    var month: YearMonth = state?.getString(STATE_MONTH)?.let(YearMonth::parse) ?: YearMonth.from(selected ?: today)
        set(value) {
            field = value
            show()
            onMonth?.invoke(value)
        }

    var onMonth: ((YearMonth) -> Unit)? = null
    private val grid = MonthGrid(context)
    private val monthLabel = InkTextView(context).apply {
        gravity = Gravity.CENTER
        isBold = true
    }

    var onDay: ((LocalDate) -> Unit)?
        get() = grid.onDay
        set(value) {
            grid.onDay = value
        }

    init {
        orientation = VERTICAL
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(iconButton(context, R.drawable.ic_chevron_left, context.getString(R.string.prev_month)).apply { setOnClickListener { step(-1) } })
            addView(monthLabel, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(iconButton(context, R.drawable.ic_chevron_right, context.getString(R.string.next_month)).apply { setOnClickListener { step(1) } })
        }, wide())
        addView(grid, wide())
        show()
    }

    fun state() = Bundle().apply { putString(STATE_MONTH, month.toString()) }

    /** Draws the weeks closer together, as far as their days stay whole, to take up no more than [heightPx]. */
    fun fitHeight(heightPx: Int) {
        val fitted = (grid.height - (height - heightPx).coerceAtLeast(0)).coerceAtLeast(grid.shortestHeight)
        if (fitted >= grid.height) return
        grid.layoutParams = grid.layoutParams.apply { height = fitted }
    }

    private fun step(months: Long) {
        month = month.plusMonths(months)
    }

    private fun show() {
        monthLabel.text = MonthGrid.title(month, locale)
        grid.show(month, today, selected)
    }

    private fun wide() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    private companion object {
        const val STATE_MONTH = "month"
    }
}
