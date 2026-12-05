package io.github.andreygladkov.inktasks.tasks

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/**
 * A rule of the Obsidian Tasks plugin's `🔁` field, for the rules it documents that step by days, weeks, months or
 * years (https://publish.obsidian.md/tasks/Getting+Started/Recurring+Tasks). Next dates follow the plugin, which
 * follows RFC 5545: a month without a day moves back to the last day that exists, a named day of the month skips
 * months that lack it.
 */
class Repeat private constructor(
    private val step: Step,
    private val count: Int,
    private val weekdays: Set<DayOfWeek>,
    private val monthDay: Int?,
    val isWhenDone: Boolean,
) {
    private enum class Step { DAY, WEEK, MONTH, YEAR }

    /** Null when the rule never comes again, as `every 12 months on the 31st` from April, which RFC 5545 skips forever. */
    fun after(date: LocalDate): LocalDate? = when (step) {
        Step.DAY -> date.plusDays(count.toLong())
        Step.WEEK -> if (weekdays.isEmpty()) date.plusWeeks(count.toLong()) else nextWeekday(date)
        Step.MONTH -> if (monthDay == null) date.plusMonths(count.toLong()) else nextMonthDay(date, monthDay)
        Step.YEAR -> date.plusYears(count.toLong())
    }

    /** The plugin's weeks start on Monday, and a rule with a count only fires in every count-th week from the first. */
    private fun nextWeekday(date: LocalDate): LocalDate {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val days = weekdays.sorted()
        days.map { monday.plusDays(it.value - 1L) }.firstOrNull { it.isAfter(date) }?.let { return it }
        return monday.plusWeeks(count.toLong()).plusDays(days.first().value - 1L)
    }

    /**
     * Any step comes back to the same month of the year within 12 steps, and a 29 February that it reaches within 4 of
     * those, so a day not found in [MONTH_STEPS] steps never comes.
     */
    private fun nextMonthDay(date: LocalDate, day: Int): LocalDate? = generateSequence(YearMonth.from(date)) { it.plusMonths(count.toLong()) }
        .take(MONTH_STEPS)
        .mapNotNull { month -> if (day == LAST_DAY) month.atEndOfMonth() else month.takeIf { day <= it.lengthOfMonth() }?.atDay(day) }
        .firstOrNull { it.isAfter(date) }

    companion object {
        private const val LAST_DAY = 0
        private const val MONTH_STEPS = 12 * 4 + 1
        private val RULE = Regex("""every(?: (\d+))? (days?|weeks?|months?|years?|weekday)(?: on (.+?))?( when done)?""")
        private val NAMED_DAYS = Regex("""every ([a-z, ]+?)( when done)?""")
        private val MONTH_DAY = Regex("""the (?:(\d{1,2})(?:st|nd|rd|th)|(last))""")
        private val LIST_SEPARATOR = Regex(""",\s*|\s+and\s+""")
        private val WEEKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

        fun parse(text: String): Repeat? {
            val rule = text.trim().lowercase().replace(Regex("""\s+"""), " ")
            RULE.matchEntire(rule)?.let { return parse(it) }
            val named = NAMED_DAYS.matchEntire(rule) ?: return null
            val days = weekdays(named.groupValues[1]) ?: return null
            return Repeat(Step.WEEK, 1, days, null, named.groupValues[2].isNotEmpty())
        }

        private fun parse(match: MatchResult): Repeat? {
            val (number, word, on, whenDone) = match.destructured
            val count = if (number.isEmpty()) 1 else number.toIntOrNull()?.takeIf { it > 0 } ?: return null
            val isWhenDone = whenDone.isNotEmpty()
            return when (word.removeSuffix("s")) {
                "day" -> if (on.isEmpty()) Repeat(Step.DAY, count, emptySet(), null, isWhenDone) else null
                "year" -> if (on.isEmpty()) Repeat(Step.YEAR, count, emptySet(), null, isWhenDone) else null
                "weekday" -> if (on.isEmpty() && number.isEmpty()) Repeat(Step.WEEK, 1, WEEKDAYS, null, isWhenDone) else null
                "week" -> {
                    val days = if (on.isEmpty()) emptySet() else weekdays(on) ?: return null
                    Repeat(Step.WEEK, count, days, null, isWhenDone)
                }
                "month" -> {
                    val day = if (on.isEmpty()) null else monthDay(on) ?: return null
                    Repeat(Step.MONTH, count, emptySet(), day, isWhenDone)
                }
                else -> null
            }
        }

        private fun weekdays(text: String): Set<DayOfWeek>? =
            text.split(LIST_SEPARATOR).map { name -> DayOfWeek.entries.firstOrNull { it.name.lowercase() == name.trim() } ?: return null }.toSet()

        private fun monthDay(text: String): Int? {
            val match = MONTH_DAY.matchEntire(text) ?: return null
            if (match.groupValues[2].isNotEmpty()) return LAST_DAY
            return match.groupValues[1].toInt().takeIf { it in 1..31 }
        }
    }
}
