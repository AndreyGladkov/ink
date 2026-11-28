package io.github.andreygladkov.inknotes.note.markdown

import org.commonmark.node.Nodes
import org.commonmark.node.SourceSpans
import org.commonmark.parser.delimiter.DelimiterProcessor
import org.commonmark.parser.delimiter.DelimiterRun

object HighlightDelimiter : DelimiterProcessor {
    override fun getOpeningCharacter() = '='
    override fun getClosingCharacter() = '='
    override fun getMinLength() = 2

    override fun process(openingRun: DelimiterRun, closingRun: DelimiterRun): Int {
        if (openingRun.length() != 2 || closingRun.length() != 2) return 0
        val opener = openingRun.opener
        val highlight = Highlight()
        val spans = SourceSpans()
        spans.addAllFrom(openingRun.getOpeners(2))
        for (node in Nodes.between(opener, closingRun.closer)) {
            highlight.appendChild(node)
            spans.addAll(node.sourceSpans)
        }
        spans.addAllFrom(closingRun.getClosers(2))
        highlight.sourceSpans = spans.sourceSpans
        opener.insertAfter(highlight)
        return 2
    }
}
