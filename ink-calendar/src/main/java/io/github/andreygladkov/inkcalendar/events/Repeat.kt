package io.github.andreygladkov.inkcalendar.events

import androidx.annotation.StringRes
import io.github.andreygladkov.inkcalendar.R
import java.time.DayOfWeek
import java.time.LocalDate

/** The repeats the event screen offers, as RFC 5545 rules; any other rule a synced event carries is kept as it is. */
enum class Repeat(private val frequency: String, @param:StringRes val label: Int, @param:StringRes val button: Int) {
    DAY("DAILY", R.string.every_day, R.string.repeat_day),
    WEEKDAY("WEEKLY", R.string.every_weekday, R.string.repeat_weekday),
    WEEK("WEEKLY", R.string.every_week, R.string.repeat_week),
    MONTH("MONTHLY", R.string.every_month, R.string.repeat_month),
    YEAR("YEARLY", R.string.every_year, R.string.repeat_year);

    val rule: String get() = if (this == WEEKDAY) "FREQ=WEEKLY;BYDAY=$WEEKDAYS" else "FREQ=$frequency"

    /** Calendar apps name a weekly event's day, so a week is written with the day the series starts on. */
    fun rule(start: LocalDate): String = if (this == WEEK) "$rule;BYDAY=${day(start.dayOfWeek)}" else rule

    companion object {
        private const val WEEKDAYS = "MO,TU,WE,TH,FR"

        fun of(rule: String?): Repeat? {
            val parts = rule.orEmpty().uppercase().split(';').map(String::trim)
                .filter { it.isNotEmpty() && it != "INTERVAL=1" && !it.startsWith("WKST=") }
                .associate { it.substringBefore('=') to it.substringAfter('=') }
            val frequency = parts["FREQ"] ?: return null
            val days = parts["BYDAY"]?.split(',')?.toSet()
            if (!setOf("FREQ", "BYDAY").containsAll(parts.keys)) return null
            return when {
                frequency == "WEEKLY" && days == WEEKDAYS.split(',').toSet() -> WEEKDAY
                frequency == "WEEKLY" && (days == null || days.size == 1) -> WEEK
                days != null -> null
                else -> entries.firstOrNull { it.frequency == frequency && it != WEEKDAY }
            }
        }

        /** A rule the screen offers is rewritten for the series' start; any other is kept word for word. */
        fun written(rule: String, start: LocalDate): String = of(rule)?.rule(start) ?: rule

        private fun day(day: DayOfWeek) = day.name.take(2)
    }
}
