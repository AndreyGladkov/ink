package io.github.andreygladkov.inktasks.tasks

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

internal class TaskLine private constructor(val indent: String, private val bullet: String, private val mark: Char, private val body: String) {
    /**
     * Obsidian draws a box with any mark but a space as checked, and the Tasks plugin's custom statuses (`[/]`, `[-]`)
     * use other marks, so only a space means open.
     */
    val isDone: Boolean get() = mark != ' '

    val due: LocalDate? get() = date(DUE)

    val doneOn: LocalDate? get() = date(DONE)

    /** Obsidian Reminder writes a date without a time for its default time of day, which is 09:00 unless changed there. */
    val reminder: LocalDateTime?
        get() = REMINDER.find(body)?.let { match ->
            val date = date(match) ?: return null
            val time = match.groupValues[2].takeIf { it.isNotEmpty() }?.let { parseTime(it) ?: return null } ?: DEFAULT_REMINDER_TIME
            date.atTime(time)
        }

    val repeat: String? get() = REPEAT.find(body)?.groupValues?.get(1)

    val repeats: Boolean get() = repeat?.let(Repeat::parse) != null

    val repeatsFrom: LocalDate? get() = due ?: date(SCHEDULED) ?: date(START)

    val title: String get() = body.trimEnd().replace(BLOCK_ID, "").replace(DUE, "").replace(DONE, "").replace(REMINDER, "").replace(REPEAT, "").replace(SPACES, " ").trim()

    /**
     * How many days the next occurrence's dates lie after this task's, or null when the task does not repeat by a rule
     * [Repeat] can follow. The Tasks plugin counts from the due date, else the scheduled date, else the start date, and
     * from the day of completion for a `when done` rule. It knows nothing of `⏰`, so a task with only a reminder counts
     * from that, or its copy would ring again at once.
     */
    fun daysToNext(today: LocalDate): Long? {
        val rule = repeat?.let(Repeat::parse) ?: return null
        val from = repeatsFrom ?: reminder?.toLocalDate() ?: return 0
        return ChronoUnit.DAYS.between(from, rule.after(if (rule.isWhenDone) today else from) ?: return null)
    }

    /** The open copy the Tasks plugin makes of a repeating task: dates moved, created today, without its done date and links. */
    fun nextOccurrence(days: Long, today: LocalDate): TaskLine {
        val unlinked = listOf(DONE, CANCELLED, ID, DEPENDS).fold(body) { text, field -> text.replace(field, "") }
        val moved = listOf(DUE, SCHEDULED, START, REMINDER).fold(unlinked) { text, field -> shift(text, field, days) }
        return TaskLine(indent, bullet, OPEN_MARK, CREATED.replace(moved, " $CREATED_SIGN $today").trimEnd())
    }

    /** The Tasks plugin writes the rule before its dates, and Obsidian Reminder needs `⏰` before the rule. */
    fun withRepeat(rule: String?): TaskLine {
        val token = rule?.let { " $REPEAT_SIGN $it" }.orEmpty()
        val existing = REPEAT.find(body)
        val changed = when {
            existing != null -> body.replaceRange(existing.range, token)
            rule == null -> body
            else -> DATE_FIELD.find(body)?.let { body.replaceRange(it.range.first, it.range.first, token) } ?: appended(token)
        }
        return TaskLine(indent, bullet, mark, changed)
    }

    fun withDone(done: Boolean, today: LocalDate): TaskLine = when {
        done == isDone -> this
        done -> TaskLine(indent, bullet, DONE_MARK, appended(" $DONE_SIGN $today"))
        else -> TaskLine(indent, bullet, OPEN_MARK, body.replace(DONE, "").trimEnd())
    }

    fun withDue(date: LocalDate?): TaskLine {
        val moving = reminder?.takeIf { it.toLocalDate() == due }
        val changed = withDueOnly(date)
        return if (moving == null) changed else changed.withReminder(date?.atTime(moving.toLocalTime()))
    }

    /**
     * Obsidian Reminder finds `⏰` only right after the description, before the Tasks plugin's fields, so a new one goes
     * before the first of them.
     */
    fun withReminder(at: LocalDateTime?): TaskLine {
        val token = at?.let { " $REMINDER_SIGN ${it.toLocalDate()} ${it.format(TIME)}" }.orEmpty()
        val existing = REMINDER.find(body)
        val changed = when {
            existing != null -> body.replaceRange(existing.range, token)
            at == null -> body
            else -> FIELD.find(body)?.let { body.replaceRange(it.range.first, it.range.first, token) } ?: appended(token)
        }
        return TaskLine(indent, bullet, mark, changed)
    }

    /** A new date goes before the done date, where the Tasks plugin writes it. */
    private fun withDueOnly(date: LocalDate?): TaskLine {
        val token = date?.let { " $DUE_SIGN $it" }.orEmpty()
        val existing = DUE.find(body)
        val done = DONE.find(body)
        val changed = when {
            existing != null -> body.replaceRange(existing.range, token)
            date == null -> body
            done != null -> body.replaceRange(done.range.first, done.range.first, token)
            else -> appended(token)
        }
        return TaskLine(indent, bullet, mark, changed)
    }

    fun withTitle(title: String): TaskLine {
        val dates = (REMINDER.findAll(body) + REPEAT.findAll(body) + DUE.findAll(body) + DONE.findAll(body)).sortedBy { it.range.first }.joinToString("") { " " + it.value.trim() }
        val blockId = BLOCK_ID.find(body.trimEnd())?.value.orEmpty()
        return TaskLine(indent, bullet, mark, title.trim() + dates + blockId)
    }

    /** Obsidian reads a block id only at the very end of the line, so a field added at the end goes before it. */
    private fun appended(token: String): String {
        val text = body.trimEnd()
        val at = BLOCK_ID.find(text)?.range?.first ?: text.length
        return text.replaceRange(at, at, token)
    }

    override fun toString() = "$indent$bullet [$mark] $body".trimEnd()

    private fun shift(text: String, field: Regex, days: Long): String = field.replace(text) { match ->
        val date = date(match) ?: return@replace match.value
        val at = match.groups[1]!!.range.first - match.range.first
        match.value.replaceRange(at, at + DATE_LENGTH, date.plusDays(days).toString())
    }

    private fun date(pattern: Regex): LocalDate? = pattern.find(body)?.let { date(it) }

    private fun date(match: MatchResult): LocalDate? = try {
        LocalDate.parse(match.groupValues[1])
    } catch (_: DateTimeParseException) {
        null
    }

    private fun parseTime(text: String): LocalTime? = try {
        LocalTime.parse(text.padStart(TIME_LENGTH, '0'))
    } catch (_: DateTimeParseException) {
        null
    }

    companion object {
        private const val OPEN_MARK = ' '
        private const val DONE_MARK = 'x'
        private const val DUE_SIGN = "📅"
        private const val DONE_SIGN = "✅"
        private const val REMINDER_SIGN = "⏰"
        private const val REPEAT_SIGN = "🔁"
        private const val CREATED_SIGN = "➕"
        private const val DATE_LENGTH = 10
        private const val TIME_LENGTH = 5
        private val TIME = DateTimeFormatter.ofPattern("HH:mm")
        private val DEFAULT_REMINDER_TIME = LocalTime.of(9, 0)
        private val LINE = Regex("""^(\s*)([-*+]) \[(.)](?: (.*))?$""")
        private val DUE = Regex("""\s*📅️?\s*(\d{4}-\d{2}-\d{2})""")
        private val DONE = Regex("""\s*✅️?\s*(\d{4}-\d{2}-\d{2})""")
        private val REMINDER = Regex("""\s*⏰️?\s*(\d{4}-\d{2}-\d{2})(?:\s+(\d{1,2}:\d{2}))?""")
        private val SCHEDULED = Regex("""\s*⏳️?\s*(\d{4}-\d{2}-\d{2})""")
        private val START = Regex("""\s*🛫️?\s*(\d{4}-\d{2}-\d{2})""")
        private val CREATED = Regex("""\s*➕️?\s*(\d{4}-\d{2}-\d{2})""")
        private val CANCELLED = Regex("""\s*❌️?\s*(\d{4}-\d{2}-\d{2})""")
        private val ID = Regex("""\s*🆔️?\s*[\w-]+""")
        private val DEPENDS = Regex("""\s*⛔️?\s*[\w-]+(?:\s*,\s*[\w-]+)*""")
        /** The Tasks plugin reads a rule as letters, digits, spaces, commas and `!`, so a tag after it is not part of it. */
        private val REPEAT = Regex("""\s*🔁️?\s*([a-zA-Z0-9, !]*[a-zA-Z0-9!])""")
        private val DATE_FIELD = Regex("""\s*(?:➕|🛫|⏳|📅|❌|✅)""")
        private val FIELD = Regex("""\s*(?:📅|✅|⏳|🛫|➕|❌|🔁|⏫|🔼|🔽|⏬|🔺|🆔|⛔)""")
        private val SPACES = Regex("""\s+""")
        internal val BLOCK_ID = Regex("""\s+\^[A-Za-z0-9-]+$""")

        fun parse(line: String): TaskLine? = LINE.matchEntire(line)?.let {
            val (indent, bullet, mark, body) = it.destructured
            TaskLine(indent, bullet, mark.single(), body)
        }

        fun create(indent: String, title: String, due: LocalDate?, reminder: LocalDateTime? = null, repeat: String? = null) =
            TaskLine(indent, "-", OPEN_MARK, title.trim()).withDue(due).withRepeat(repeat).withReminder(reminder)
    }
}
