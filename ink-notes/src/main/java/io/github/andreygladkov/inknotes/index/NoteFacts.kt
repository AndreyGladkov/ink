package io.github.andreygladkov.inknotes.index

import io.github.andreygladkov.inknotes.note.markdown.NoteParser
import io.github.andreygladkov.inknotes.note.markdown.Tag
import io.github.andreygladkov.inknotes.note.markdown.WikiLink
import io.github.andreygladkov.inknotes.vault.Attachment
import org.commonmark.node.Link
import org.commonmark.node.Node
import java.net.URLDecoder

data class NoteFacts(val path: String, val modified: Long, val links: List<String>, val tags: List<String>, val text: String) {
    companion object {
        private val SCHEME = Regex("^[a-z][a-z0-9+.-]*:", RegexOption.IGNORE_CASE)

        fun of(path: String, modified: Long, source: String): NoteFacts {
            val note = NoteParser.parse(source)
            val links = mutableListOf<String>()
            val tags = note.tags.toMutableList()
            walk(note.document) { node ->
                when (node) {
                    is WikiLink -> if (node.note.isNotEmpty() && !Attachment.isImage(node.note)) links += node.note
                    is Link -> node.destination.takeIf { it.isNotEmpty() && !SCHEME.containsMatchIn(it) && !it.startsWith("#") }?.let { links += decode(it).substringBefore('#').removeSuffix(".md") }
                    is Tag -> tags += node.name
                }
            }
            return NoteFacts(path, modified, links.distinct(), tags.distinct(), source)
        }

        private fun walk(node: Node, visit: (Node) -> Unit) {
            visit(node)
            generateSequence(node.firstChild) { it.next }.forEach { walk(it, visit) }
        }

        private fun decode(destination: String) = runCatching { URLDecoder.decode(destination.replace("+", "%2B"), "UTF-8") }.getOrDefault(destination)
    }
}
