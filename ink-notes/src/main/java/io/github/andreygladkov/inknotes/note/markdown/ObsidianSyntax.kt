package io.github.andreygladkov.inknotes.note.markdown

import org.commonmark.node.AbstractVisitor
import org.commonmark.node.BlockQuote
import org.commonmark.node.Code
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.Text
import org.commonmark.parser.PostProcessor

object ObsidianSyntax : PostProcessor {
    private val INLINE = Regex("(!?)\\[\\[([^\\[\\]\\n]+?)]]|(?<=^|[\\s(\\[])#([\\p{L}\\p{N}_/\\-]*[\\p{L}_/\\-][\\p{L}\\p{N}_/\\-]*)|(https?://[^\\s<>\\[\\]]+)")
    private const val URL_TRAILING = ".,;:!?\"'"
    private val CALLOUT = Regex("^\\[!([^\\]]+)][+-]?[ \\t]*(.*)$", RegexOption.DOT_MATCHES_ALL)
    private val BLOCK_ID = Regex("[ \\t]+\\^[A-Za-z0-9-]+$")
    private val LONE_BLOCK_ID = Regex("^\\^[A-Za-z0-9-]+$")

    override fun process(node: Node): Node {
        node.accept(Callouts)
        node.accept(Paragraphs)
        node.accept(InlineSyntax)
        return node
    }

    private object Callouts : AbstractVisitor() {
        override fun visit(blockQuote: BlockQuote) {
            visitChildren(blockQuote)
            val paragraph = blockQuote.firstChild as? Paragraph ?: return
            val firstLine = generateSequence(paragraph.firstChild) { it.next }.takeWhile { it !is SoftLineBreak && it !is HardLineBreak }.toList()
            val match = CALLOUT.matchEntire(firstLine.joinToString("") { plainText(it) }) ?: return
            val title = match.groupValues[2].trim().takeIf { it.isNotEmpty() }
            val callout = Callout(match.groupValues[1].trim().lowercase(), title)
            val lineBreak = firstLine.last().next
            firstLine.forEach(Node::unlink)
            lineBreak?.unlink()
            if (paragraph.firstChild == null) paragraph.unlink()
            generateSequence(blockQuote.firstChild) { it.next }.toList().forEach(callout::appendChild)
            blockQuote.insertBefore(callout)
            blockQuote.unlink()
        }
    }

    private object Paragraphs : AbstractVisitor() {
        override fun visit(paragraph: Paragraph) {
            val text = plainText(paragraph).trim()
            when {
                text.length >= 4 && text.startsWith("$$") && text.endsWith("$$") -> {
                    paragraph.insertBefore(MathBlock(text.removeSurrounding("$$").trim()).apply { sourceSpans = paragraph.sourceSpans })
                    paragraph.unlink()
                }
                LONE_BLOCK_ID.matches(text) -> paragraph.unlink()
                else -> (paragraph.lastChild as? Text)?.let { last -> last.literal = last.literal.replace(BLOCK_ID, "") }
            }
        }
    }

    private object InlineSyntax : AbstractVisitor() {
        override fun visit(text: Text) {
            if (generateSequence(text.parent) { it.parent }.any { it is Link }) return
            val literal = text.literal
            var end = 0
            for (match in INLINE.findAll(literal)) {
                if (match.range.first < end) continue
                if (match.range.first > end) text.insertBefore(Text(literal.substring(end, match.range.first)))
                val url = match.groups[4]?.value?.let(::trimUrl)
                if (url != null) {
                    text.insertBefore(Link(url, null).apply { appendChild(Text(url)) })
                    end = match.range.first + url.length
                    continue
                }
                text.insertBefore(inlineNode(match))
                end = match.range.last + 1
            }
            if (end == 0) return
            if (end < literal.length) text.insertBefore(Text(literal.substring(end)))
            text.unlink()
        }

        private fun trimUrl(url: String): String {
            var trimmed = url.trimEnd { it in URL_TRAILING }
            while (trimmed.endsWith(')') && trimmed.count { it == ')' } > trimmed.count { it == '(' }) trimmed = trimmed.dropLast(1).trimEnd { it in URL_TRAILING }
            return trimmed
        }

        private fun inlineNode(match: MatchResult): Node {
            val (embed, link, tag) = match.destructured
            if (link.isEmpty()) return Tag(tag)
            val target = link.substringBefore('|').trim()
            val alias = link.substringAfter('|', "").trim().takeIf { it.isNotEmpty() }
            return WikiLink(target, alias, embed.isNotEmpty())
        }
    }

    fun plainText(node: Node): String = when (node) {
        is Text -> node.literal
        is Code -> node.literal
        is SoftLineBreak, is HardLineBreak -> "\n"
        else -> generateSequence(node.firstChild) { it.next }.joinToString("") { plainText(it) }
    }
}
