package io.github.andreygladkov.ink.ui

import android.content.Context
import android.icu.util.Calendar
import android.icu.util.ULocale
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Always six weeks tall, so what sits under the grid stays put from month to month; weekends are in bold. Given less
 * height than its weeks ask for, the weeks share what there is.
 */
class MonthGrid(context: Context) : LinearLayout(context) {
    private val locale get() = resources.configuration.locales[0]
    private val cells = mutableListOf<DayCell>()

    val days: List<DayCell> get() = cells
    var onDay: ((LocalDate) -> Unit)? = null

    init {
        orientation = VERTICAL
        val first = firstDayOfWeek(locale)
        val weekdays = List(DAYS_IN_WEEK) { first.plus(it.toLong()) }
        addView(weekdayRow(weekdays), wide())
        repeat(WEEKS) { addView(weekRow(weekdays), LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)) }
    }

    /** The least height, once measured, at which every week still shows its days whole. */
    val shortestHeight: Int get() = getChildAt(0).measuredHeight + WEEKS * cells.first().shortestHeight + paddingTop + paddingBottom

    fun show(month: YearMonth, today: LocalDate, selected: LocalDate?, marks: Map<LocalDate, Int> = emptyMap()) {
        val start = firstShown(month, firstDayOfWeek(locale))
        cells.forEachIndexed { index, cell ->
            val date = start.plusDays(index.toLong())
            cell.visibility = if (YearMonth.from(date) == month) View.VISIBLE else View.INVISIBLE
            cell.text = String.format(locale, "%d", date.dayOfMonth)
            cell.isToday = date == today
            cell.isSelected = date == selected
            cell.marks = marks[date] ?: 0
            cell.contentDescription = date.toString()
            cell.setOnClickListener { onDay?.invoke(date) }
        }
    }

    private fun weekdayRow(weekdays: List<DayOfWeek>) = LinearLayout(context).apply {
        val gap = (GAP_DP * resources.displayMetrics.density).roundToInt()
        weekdays.forEach { day ->
            addView(InkTextView(context).apply {
                text = day.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
                isBold = isWeekend(day, locale)
                textScale = InkStyle.SECONDARY_SCALE
                gravity = Gravity.CENTER
                setPadding(0, gap, 0, gap)
            }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun weekRow(weekdays: List<DayOfWeek>) = LinearLayout(context).apply {
        weekdays.forEach { day ->
            val cell = DayCell(context).apply { isBold = isWeekend(day, locale) }
            cells += cell
            addView(cell, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
    }

    private fun wide() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    companion object {
        const val WEEKS = 6
        const val DAYS_IN_WEEK = 7
        private const val GAP_DP = 8f

        /** A language set without a country ("ru") would start weeks on Sunday; its likely country decides instead. */
        fun firstDayOfWeek(locale: Locale): DayOfWeek =
            DayOfWeek.SUNDAY.plus(Calendar.getInstance(ULocale.addLikelySubtags(ULocale.forLocale(locale))).firstDayOfWeek - 1L)

        /** The weekend of the locale's likely country, which in some countries is not Saturday and Sunday. */
        fun isWeekend(day: DayOfWeek, locale: Locale): Boolean {
            val week = Calendar.getWeekDataForRegion(ULocale.addLikelySubtags(ULocale.forLocale(locale)).country)
            val icuDay = day.value % DAYS_IN_WEEK + 1
            val length = (week.weekendCease - week.weekendOnset + DAYS_IN_WEEK) % DAYS_IN_WEEK
            return (icuDay - week.weekendOnset + DAYS_IN_WEEK) % DAYS_IN_WEEK <= length
        }

        fun firstShown(month: YearMonth, firstDay: DayOfWeek): LocalDate =
            month.atDay(1).let { it.minusDays(((it.dayOfWeek.value - firstDay.value + DAYS_IN_WEEK) % DAYS_IN_WEEK).toLong()) }

        fun title(month: YearMonth, locale: Locale): String =
            month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar { it.titlecase(locale) }
    }
}
