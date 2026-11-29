package io.github.andreygladkov.inknotes.note.markdown

import org.commonmark.node.CustomBlock
import org.commonmark.node.CustomNode

class WikiLink(val target: String, val alias: String?, val isEmbed: Boolean) : CustomNode() {
    val note: String get() = target.substringBefore('#')
    val section: String? get() = target.substringAfter('#', "").takeIf { it.isNotEmpty() }
}

class Highlight : CustomNode()

class Tag(val name: String) : CustomNode()

class Callout(val type: String, val title: String?) : CustomBlock()

class MathBlock(var literal: String) : CustomBlock()

class BlockId(val id: String) : CustomNode()

/** A `^id` on a line of its own names the block before it. */
class BlockAnchor(val id: String) : CustomBlock()
