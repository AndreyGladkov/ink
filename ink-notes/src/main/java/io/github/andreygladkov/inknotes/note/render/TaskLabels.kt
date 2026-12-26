package io.github.andreygladkov.inknotes.note.render

import android.content.Context
import io.github.andreygladkov.ink.ui.DatePatterns
import io.github.andreygladkov.inknotes.R
import io.github.andreygladkov.inknotes.note.markdown.TaskFields
import java.time.LocalDate
import java.time.LocalTime

class TaskLabel(val text: String, val isOverdue: Boolean = false)

class TaskLabels(private val context: Context, private val today: LocalDate) {
    private val locale = context.resources.configuration.locales[0]
    private val thisYear = DatePatterns.formatter(locale, "dMMM")
    private val otherYear = DatePatterns.formatter(locale, "dMMMyyyy")
    private val timeOfDay = DatePatterns.time(context, locale)

    /** Once a task is done, only the day it was done on still says something. */
    fun of(fields: TaskFields, isDone: Boolean): List<TaskLabel> {
        if (isDone) return listOfNotNull(fields.done?.let { TaskLabel(context.getString(R.string.task_done_on, day(it))) })
        val reminder = fields.reminder
        val isWithDue = reminder != null && reminder.date == fields.due
        val due = fields.due?.let { TaskLabel(moment(it, reminder?.time?.takeIf { isWithDue }).replaceFirstChar { first -> first.titlecase(locale) }, it.isBefore(today)) }
        val separate = reminder?.takeUnless { isWithDue }?.let { TaskLabel(context.getString(R.string.task_reminder_on, moment(it.date, it.time))) }
        val repeat = fields.repeat?.let { TaskLabel("$REPEAT_SIGN\u00A0$it") }
        return listOfNotNull(due, separate, repeat) + fields.others.map { (sign, date) -> TaskLabel("$sign\u00A0${day(date)}") }
    }

    private fun moment(date: LocalDate, time: LocalTime?) = if (time == null) day(date) else "${day(date)}, ${time.format(timeOfDay)}"

    private fun day(date: LocalDate): String = when (date) {
        today -> context.getString(R.string.today)
        today.plusDays(1) -> context.getString(R.string.tomorrow)
        today.minusDays(1) -> context.getString(R.string.yesterday)
        else -> date.format(if (date.year == today.year) thisYear else otherYear)
    }

    companion object {
        const val REPEAT_SIGN = "🔁"
    }
}
