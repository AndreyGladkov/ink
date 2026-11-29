package io.github.andreygladkov.inknotes.note.markdown

import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.Node
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser

class ParsedNote(val tags: List<String>, val document: Node, val bodyLine: Int = 0, val sourceLines: List<String> = emptyList())

object NoteParser {
    private const val BYTE_ORDER_MARK = "\uFEFF"
    private val CODE_OR_COMMENT = Regex("(`+)[\\s\\S]*?\\1|%%[\\s\\S]*?%%")
    private val FENCE = Regex("^ {0,3}(```|~~~)")

    private val parser: Parser = Parser.builder()
        .extensions(listOf(TablesExtension.create(), StrikethroughExtension.create(), TaskListItemsExtension.create()))
        .customDelimiterProcessor(HighlightDelimiter)
        .postProcessor(ObsidianSyntax)
        .includeSourceSpans(IncludeSourceSpans.BLOCKS)
        .build()

    fun parse(source: String): ParsedNote {
        val frontmatter = Frontmatter.split(source)
        val body = withoutComments(frontmatter.body)
        val document = parser.parse(body)
        rawMath(document, body)
        return ParsedNote(frontmatter.tags, document, frontmatter.bodyLine, source.removePrefix(BYTE_ORDER_MARK).split('\n'))
    }

    private fun withoutComments(text: String): String {
        val result = StringBuilder()
        val outside = StringBuilder()
        var fence: String? = null
        fun flushOutside() {
            result.append(outside.replace(CODE_OR_COMMENT) { if (it.value.startsWith("%%")) "\n".repeat(it.value.count { char -> char == '\n' }) else it.value })
            outside.clear()
        }
        for (line in text.split('\n').let { lines -> lines.mapIndexed { index, line -> if (index < lines.lastIndex) "$line\n" else line } }) {
            val marker = FENCE.find(line)?.groupValues?.get(1)
            when {
                fence != null -> {
                    result.append(line)
                    if (marker == fence) fence = null
                }
                marker != null -> {
                    flushOutside()
                    fence = marker
                    result.append(line)
                }
                else -> outside.append(line)
            }
        }
        flushOutside()
        return result.toString()
    }

    private fun rawMath(node: Node, input: String) {
        if (node is MathBlock && node.sourceSpans.isNotEmpty()) {
            val raw = node.sourceSpans.joinToString("\n") { input.substring(it.inputIndex, it.inputIndex + it.length) }.trim()
            node.literal = raw.removeSurrounding("$$").trim()
        }
        generateSequence(node.firstChild) { it.next }.forEach { rawMath(it, input) }
    }
}
