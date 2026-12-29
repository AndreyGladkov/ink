package io.github.andreygladkov.inkbrowser.prompts

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale

/** A date or time field of a page, whose values are written as HTML has them. A month or a week is chosen by any day of it. */
class MomentRequest(val kind: Kind, val value: String, min: String = "", max: String = "") {
    enum class Kind(val hasDay: Boolean, val hasTime: Boolean) {
        DATE(true, false), MONTH(true, false), WEEK(true, false), TIME(false, true), DATE_TIME(true, true)
    }

    /** A limit written wrong is no limit, as in HTML. */
    private val min = min.takeIf(::isValid).orEmpty()
    private val max = max.takeIf(::isValid).orEmpty()

    val day: LocalDate? = dayOf(value)

    /** The month to open on: that of the value, or the one nearest to [today] that has days to choose. */
    fun firstMonth(today: LocalDate): YearMonth {
        val earliest = dayOf(min)
        val latest = dayOf(max)
        return YearMonth.from(day ?: when {
            latest != null && today > latest -> latest
            earliest != null && today < earliest -> earliest
            else -> today
        })
    }

    private fun dayOf(value: String): LocalDate? = parsed(value) {
        when (kind) {
            Kind.DATE -> LocalDate.parse(value)
            Kind.MONTH -> YearMonth.parse(value).atDay(1)
            Kind.WEEK -> LocalDate.parse("$value-1", DateTimeFormatter.ISO_WEEK_DATE)
            Kind.DATE_TIME -> LocalDate.parse(value.substringBefore('T'))
            Kind.TIME -> null
        }
    }

    val time: LocalTime? = timeOf(value)

    private fun timeOf(value: String): LocalTime? = parsed(value) { if (kind.hasTime) LocalTime.parse(value.substringAfter('T')) else null }

    private fun isValid(value: String) = (!kind.hasDay || dayOf(value) != null) && (!kind.hasTime || timeOf(value) != null)

    fun answer(day: LocalDate?, time: LocalTime?): String = when (kind) {
        Kind.DATE -> day.toString()
        Kind.MONTH -> YearMonth.from(day).toString()
        Kind.WEEK -> "%04d-W%02d".format(Locale.ROOT, day!!.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        Kind.TIME -> HOUR_MINUTE.format(time)
        Kind.DATE_TIME -> "${day}T${HOUR_MINUTE.format(time)}"
    }

    /** Values of one kind are written alike, so their order is that of their text. A day alone is held against the days of the limits. */
    fun allows(answer: String): Boolean {
        val length = answer.length
        return (min.isEmpty() || answer >= min.take(length)) && (max.isEmpty() || answer <= max.take(length))
    }

    /** From 22:00 to 06:00 is a span over midnight that HTML allows for a time alone. */
    fun allowsTime(answer: String): Boolean =
        if (kind == Kind.TIME && min.isNotEmpty() && max.isNotEmpty() && min > max) answer >= min.take(answer.length) || answer <= max.take(answer.length) else allows(answer)

    private fun <T> parsed(value: String, parse: () -> T?): T? = try {
        if (value.isEmpty()) null else parse()
    } catch (_: DateTimeException) {
        null
    }

    private companion object {
        val HOUR_MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    }
}
