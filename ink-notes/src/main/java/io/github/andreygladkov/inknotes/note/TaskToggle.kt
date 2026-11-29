package io.github.andreygladkov.inknotes.note

import io.github.andreygladkov.inknotes.note.render.Task

object TaskToggle {
    private const val BYTE_ORDER_MARK = "\uFEFF"
    private val BOX = Regex("^([ \\t]*(?:>[ \\t]*)*(?:[-*+]|\\d+[.)])[ \\t]+\\[)([ xX])(])")

    fun toggle(text: String, task: Task): String? {
        var start = 0
        repeat(task.line) {
            val next = text.indexOf('\n', start)
            if (next < 0) return null
            start = next + 1
        }
        if (task.line == 0 && text.startsWith(BYTE_ORDER_MARK)) start = BYTE_ORDER_MARK.length
        val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
        val line = text.substring(start, end)
        if (line != task.source) return null
        val match = BOX.find(line) ?: return null
        val box = match.groups[2]!!.range.first + start
        return text.substring(0, box) + (if (match.groupValues[2] == " ") "x" else " ") + text.substring(box + 1)
    }
}
