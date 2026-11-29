package io.github.andreygladkov.inknotes.index

import io.github.andreygladkov.inknotes.vault.Note

class Match(val note: Note, val snippet: String)

object NoteSearch {
    private const val LIMIT = 100
    private const val SNIPPET = 90

    fun find(query: String, notes: List<Note>, facts: Map<String, NoteFacts>): List<Match> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("#") && trimmed.none { it.isWhitespace() }) return byTag(trimmed.removePrefix("#"), notes, facts)
        val words = trimmed.split(Regex("\\s+"))
        return notes.mapNotNull { note ->
            val text = facts[note.path]?.text
            if (!words.all { note.name.contains(it, ignoreCase = true) || text?.contains(it, ignoreCase = true) == true }) return@mapNotNull null
            Triple(note, words.count { note.name.contains(it, ignoreCase = true) }, snippet(text, words))
        }.sortedWith(compareByDescending<Triple<Note, Int, String>> { it.second }.thenByDescending { it.first.modified })
            .take(LIMIT).map { Match(it.first, it.third) }
    }

    private fun byTag(tag: String, notes: List<Note>, facts: Map<String, NoteFacts>): List<Match> {
        val wanted = tag.lowercase()
        return notes.filter { note ->
            facts[note.path]?.tags.orEmpty().any { it.lowercase() == wanted || it.lowercase().startsWith("$wanted/") }
        }.sortedByDescending { it.modified }.take(LIMIT).map { Match(it, "") }
    }

    private fun snippet(text: String?, words: List<String>): String {
        if (text == null) return ""
        val at = words.map { text.indexOf(it, ignoreCase = true) }.filter { it >= 0 }.minOrNull() ?: return ""
        val lineStart = text.lastIndexOf('\n', at).let { if (it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', at).let { if (it < 0) text.length else it }
        val start = maxOf(lineStart, at - SNIPPET / 3)
        val end = minOf(lineEnd, start + SNIPPET)
        return (if (start > lineStart) "…" else "") + text.substring(start, end).trim() + (if (end < lineEnd) "…" else "")
    }
}
