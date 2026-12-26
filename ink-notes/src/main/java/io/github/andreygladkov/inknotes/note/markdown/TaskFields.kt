package io.github.andreygladkov.inknotes.note.markdown

import org.commonmark.node.Node
import org.commonmark.node.Text
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

data class TaskReminder(val date: LocalDate, val time: LocalTime?)

/** What the Obsidian plugins Tasks and Reminder write after a task's words, such as `⏰ 2026-12-23 14:00 📅 2026-12-23`. */
data class TaskFields(
    val due: LocalDate? = null,
    val done: LocalDate? = null,
    val reminder: TaskReminder? = null,
    val repeat: String? = null,
    val others: List<Pair<String, LocalDate>> = emptyList(),
) {
    companion object {
        private const val DATE = """(\d{4}-\d{2}-\d{2})"""
        private const val DUE_SIGN = "📅"
        private const val DONE_SIGN = "✅"
        private const val TIME_LENGTH = 5
        private val DATED = Regex("""\s*(📅|✅|⏳|🛫|➕|❌)\uFE0F?\s*$DATE""")
        private val REMINDER = Regex("""\s*⏰\uFE0F?\s*$DATE(?:\s+(\d{1,2}:\d{2}))?""")
        private val REPEAT = Regex("""\s*🔁\uFE0F?\s*(every[a-zA-Z0-9, !]*[a-zA-Z0-9!])""", RegexOption.IGNORE_CASE)

        /** Takes the fields out of the text among [nodes]; a field that cannot be read stays in it. */
        fun takeFrom(nodes: List<Node>): TaskFields = nodes.filterIsInstance<Text>().fold(TaskFields()) { fields, node -> fields.takeFrom(node) }

        private fun TaskFields.takeFrom(node: Text): TaskFields {
            var fields = this
            var text = REMINDER.replace(node.literal) { match ->
                val date = date(match.groupValues[1]) ?: return@replace match.value
                val time = match.groupValues[2].takeIf { it.isNotEmpty() }?.let { time(it) ?: return@replace match.value }
                fields = fields.copy(reminder = TaskReminder(date, time))
                ""
            }
            text = REPEAT.replace(text) { match ->
                fields = fields.copy(repeat = match.groupValues[1])
                ""
            }
            text = DATED.replace(text) { match ->
                val (sign, written) = match.destructured
                val date = date(written) ?: return@replace match.value
                fields = when (sign) {
                    DUE_SIGN -> fields.copy(due = date)
                    DONE_SIGN -> fields.copy(done = date)
                    else -> fields.copy(others = fields.others + (sign to date))
                }
                ""
            }
            node.literal = text
            return fields
        }

        private fun date(text: String): LocalDate? = try {
            LocalDate.parse(text)
        } catch (_: DateTimeParseException) {
            null
        }

        private fun time(text: String): LocalTime? = try {
            LocalTime.parse(text.padStart(TIME_LENGTH, '0'))
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
