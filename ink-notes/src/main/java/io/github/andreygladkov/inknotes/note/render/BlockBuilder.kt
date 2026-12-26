package io.github.andreygladkov.inknotes.note.render

import android.content.Context
import android.graphics.Bitmap
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.eink.MonochromeEmoji
import io.github.andreygladkov.ink.ui.IconSpan
import io.github.andreygladkov.inknotes.R
import io.github.andreygladkov.inknotes.note.markdown.BlockAnchor
import io.github.andreygladkov.inknotes.note.markdown.BlockId
import io.github.andreygladkov.inknotes.note.markdown.Callout
import io.github.andreygladkov.inknotes.note.markdown.Highlight
import io.github.andreygladkov.inknotes.note.markdown.MathBlock
import io.github.andreygladkov.inknotes.note.markdown.ObsidianSyntax
import io.github.andreygladkov.inknotes.note.markdown.ParsedNote
import io.github.andreygladkov.inknotes.note.markdown.Tag
import io.github.andreygladkov.inknotes.note.markdown.TaskFields
import io.github.andreygladkov.inknotes.note.markdown.WikiLink
import io.github.andreygladkov.inknotes.vault.Attachment
import io.github.andreygladkov.inknotes.vault.Note
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.node.BlockQuote
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListBlock
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import java.net.URLDecoder
import java.time.LocalDate
import org.commonmark.ext.gfm.tables.TableBlock as MarkdownTable

class LoadedImage(val bitmap: Bitmap, val documentId: String)

fun interface ImageLoader {
    fun load(target: String): LoadedImage?
}

fun interface NoteLinks {
    fun exists(target: String): Boolean
}

class BlockBuilder(
    private val context: Context,
    private val typography: Typography,
    private val images: ImageLoader,
    private val links: NoteLinks = NoteLinks { true },
    today: LocalDate = LocalDate.now(),
) {
    private val taskLabels = TaskLabels(context, today)
    private val blocks = mutableListOf<Block>()
    private val containers = mutableListOf<Container>()
    private var nextContainerId = 0
    private var nextGap = Gap.NONE
    private var pendingMarker: CharSequence? = null
    private var pendingTask: Task? = null
    private val pendingAnchors = mutableListOf<String>()
    private val firstBlockOf = HashMap<Node, Int>()
    private var bodyLine = 0
    private var sourceLines = emptyList<String>()

    fun build(note: ParsedNote, backlinks: List<Note> = emptyList()): List<Block> {
        bodyLine = note.bodyLine
        sourceLines = note.sourceLines
        if (note.tags.isNotEmpty()) {
            val line = Inline(scale = InkStyle.SECONDARY_SCALE)
            note.tags.forEachIndexed { index, tag ->
                if (index > 0) line.append(" ")
                line.tag(tag)
            }
            addText(line.text())
        }
        children(note.document)
        if (backlinks.isNotEmpty()) addBacklinks(backlinks)
        return blocks
    }

    private fun addBacklinks(notes: List<Note>) {
        nextGap = Gap.SECTION
        val title = Inline(isBold = true)
        title.append(context.getString(R.string.backlinks, notes.size))
        addText(title.text())
        notes.forEach { note ->
            nextGap = Gap.ITEM
            val line = Inline()
            line.styled({ link = LinkTarget.Note(note.path.removeSuffix(Note.EXTENSION)) }) { line.append(note.name) }
            addText(line.text())
        }
    }

    private fun block(node: Node) {
        val first = blocks.size
        render(node)
        if (blocks.size > first) firstBlockOf[node] = first
    }

    private fun render(node: Node) {
        when (node) {
            is Heading -> heading(node)
            is Paragraph -> paragraph(node)
            is ListBlock -> list(node)
            is BlockQuote -> inside(Container.Kind.QUOTE) { children(node) }
            is Callout -> callout(node)
            is FencedCodeBlock -> code(node.literal)
            is IndentedCodeBlock -> code(node.literal)
            is MathBlock -> code(node.literal)
            is ThematicBreak -> add(RuleBlock(containers.toList(), takeGap()))
            is HtmlBlock -> html(node.literal)
            is MarkdownTable -> table(node)
            is BlockAnchor -> node.previous?.let(firstBlockOf::get)?.let { blocks[it].anchors += "^" + node.id }
            else -> children(node)
        }
    }

    private fun children(node: Node) = generateSequence(node.firstChild) { it.next }.toList().forEach(::block)

    private fun heading(node: Heading) {
        if (blocks.isNotEmpty()) nextGap = Gap.SECTION
        val inline = Inline(scale = Typography.headingScale(node.level), isBold = true)
        inline.children(node)
        pendingAnchors += ObsidianSyntax.plainText(node).trim()
        addText(inline.text(), isHeading = true)
    }

    private fun paragraph(node: Paragraph) {
        val first = blocks.size
        val inline = Inline(canHoldBlocks = true)
        val task = pendingTask
        if (task == null) inline.children(node) else inline.task(node, task.isDone)
        inline.flush()
        if (pendingAnchors.isNotEmpty() && blocks.size > first) blocks.last().anchors += pendingAnchors
        pendingAnchors.clear()
    }

    private fun list(node: ListBlock) {
        if (pendingMarker != null) addText("")
        val start = (node as? OrderedList)?.markerStartNumber ?: 1
        val itemGap = if (node.isTight) Gap.ITEM else Gap.PARAGRAPH
        inside(Container.Kind.LIST) {
            generateSequence(node.firstChild) { it.next }.filterIsInstance<ListItem>().forEachIndexed { index, item ->
                if (index > 0) nextGap = itemGap
                pendingMarker = marker(node, item, start + index)
                val itemBlocks = blocks.size
                generateSequence(item.firstChild) { it.next }.toList().forEachIndexed { childIndex, child ->
                    if (childIndex > 0 && node.isTight && child !is ListBlock) nextGap = Gap.ITEM
                    if (child is ListBlock && node.isTight) nextGap = Gap.ITEM
                    block(child)
                }
                if (blocks.size == itemBlocks) addText("")
                pendingMarker = null
                pendingTask = null
            }
        }
        nextGap = Gap.PARAGRAPH
    }

    private fun marker(list: ListBlock, item: ListItem, number: Int): CharSequence {
        val task = (item.firstChild as? TaskListItemMarker) ?: (item.firstChild?.firstChild as? TaskListItemMarker)
        if (task != null) {
            task.unlink()
            pendingTask = item.sourceSpans.firstOrNull()?.let { span ->
                val line = bodyLine + span.lineIndex
                Task(line, sourceLines.getOrElse(line) { "" }, task.isChecked)
            }
            val box = SpannableStringBuilder("☐")
            box.setSpan(IconSpan(context, if (task.isChecked) R.drawable.ic_check_box else R.drawable.ic_check_box_outline), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return box
        }
        val depth = containers.count { it.kind == Container.Kind.LIST }
        return if (list is OrderedList) "$number." else BULLETS[(depth - 1) % BULLETS.size]
    }

    private fun callout(node: Callout) = inside(Container.Kind.FRAME) {
        val word = node.type.replaceFirstChar { it.uppercaseChar() }
        val title = Inline(isBold = true)
        title.append(if (node.title == null) word else "$word · ${node.title}")
        addText(title.text())
        children(node)
    }

    private fun code(literal: String) = inside(Container.Kind.FRAME) {
        val inline = Inline(scale = CODE_SCALE, isMono = true)
        inline.append(literal.trimEnd('\n'))
        addText(inline.text(), isCode = true)
    }

    private fun html(literal: String) {
        val text = literal.replace(HTML_COMMENT, "").replace(HTML_BREAK, "\n").replace(HTML_TAG, "").trim()
        if (text.isEmpty()) return
        val inline = Inline()
        inline.append(text)
        addText(inline.text())
    }

    private fun table(node: MarkdownTable) {
        val rows = all(node).filterIsInstance<TableCell>().groupBy { it.parent }.values.map { cells ->
            cells.map { cell ->
                val inline = Inline(isBold = cell.isHeader)
                inline.children(cell)
                inline.text()
            }
        }
        if (rows.isNotEmpty()) add(TableBlock(containers.toList(), takeGap(), rows))
    }

    private fun all(node: Node): List<Node> = listOf(node) + generateSequence(node.firstChild) { it.next }.flatMap { all(it) }

    private inline fun inside(kind: Container.Kind, content: () -> Unit) {
        containers += Container(kind, nextContainerId++)
        content()
        containers.removeAt(containers.lastIndex)
    }

    private fun takeGap(): Gap = (if (blocks.isEmpty()) Gap.NONE else nextGap).also { nextGap = Gap.PARAGRAPH }

    private fun add(block: Block) {
        block.anchors += pendingAnchors
        pendingAnchors.clear()
        blocks += block
    }

    private fun addText(text: CharSequence, isHeading: Boolean = false, isCode: Boolean = false) {
        val marker = pendingMarker
        val task = pendingTask
        pendingMarker = null
        pendingTask = null
        add(TextBlock(containers.toList(), takeGap(), MonochromeEmoji.apply(context, text) ?: "", marker, isHeading, isCode, task))
    }

    private fun addImage(target: String, label: String) {
        val loaded = images.load(target) ?: return addMissingImage(label)
        add(ImageBlock(containers.toList(), takeGap(), loaded.bitmap, loaded.documentId))
    }

    private fun addMissingImage(label: String) {
        val inline = Inline(isItalic = true)
        inline.append("[$label]")
        addText(inline.text())
    }

    private inner class Inline(
        private var scale: Float = 1f,
        private var isBold: Boolean = false,
        private var isItalic: Boolean = false,
        private var isMono: Boolean = false,
        private val canHoldBlocks: Boolean = false,
    ) {
        private var out = SpannableStringBuilder()
        private var isStruck = false
        private var isHighlighted = false
        var link: LinkTarget? = null

        fun text(): CharSequence = out.trim('\n', ' ')

        fun flush() {
            val text = text()
            if (text.isNotBlank() || pendingMarker != null) addText(text)
            out = SpannableStringBuilder()
        }

        fun children(node: Node) = generateSequence(node.firstChild) { it.next }.toList().forEach(::node)

        /** The dates are written at the end of the task's own line, so they are shown under it, above the lines that describe it. */
        fun task(node: Node, isDone: Boolean) {
            val nodes = generateSequence(node.firstChild) { it.next }.toList()
            val ownLine = nodes.takeWhile { it !is SoftLineBreak && it !is HardLineBreak }
            val labels = taskLabels.of(TaskFields.takeFrom(ownLine), isDone)
            ownLine.forEach(::node)
            val description = nodes.drop(ownLine.size + 1)
            if (labels.isNotEmpty()) {
                if (text().isNotEmpty()) append("\n")
                styled({ scale = InkStyle.SECONDARY_SCALE }) {
                    labels.forEachIndexed(::label)
                    if (description.isNotEmpty()) append("\n")
                }
            } else if (description.isNotEmpty()) append("\n")
            description.forEach(::node)
        }

        private fun label(index: Int, label: TaskLabel) {
            if (index > 0) append(" · ")
            if (label.isOverdue) styled({ isHighlighted = true }) { append("\u00A0${label.text}\u00A0") } else append(label.text)
        }

        private fun node(node: Node) {
            when (node) {
                is Text -> append(node.literal)
                is Code -> styled({ isMono = true }) { append(node.literal) }
                is Emphasis -> styled({ isItalic = true }) { children(node) }
                is StrongEmphasis -> styled({ isBold = true }) { children(node) }
                is Strikethrough -> styled({ isStruck = true }) { children(node) }
                is Highlight -> styled({ isHighlighted = true }) { children(node) }
                is Link -> link(node)
                is WikiLink -> wikiLink(node)
                is Image -> image(node)
                is Tag -> tag(node.name)
                is BlockId -> pendingAnchors += "^" + node.id
                is SoftLineBreak, is HardLineBreak -> append("\n")
                is HtmlInline -> if (HTML_BREAK.matches(node.literal)) append("\n")
                else -> children(node)
            }
        }

        private fun link(node: Link) {
            val destination = node.destination
            val images = generateSequence(node.firstChild) { it.next }.toList()
            if (images.isNotEmpty() && images.all { it is Image }) {
                val target = if (WEB.containsMatchIn(destination)) LinkTarget.Web(destination) else LinkTarget.Note(decode(destination).removeSuffix(".md"))
                styled({ link = target }) {
                    append(images.joinToString(" ") { label(it as Image) })
                    if (target is LinkTarget.Web) append(WEB_MARK)
                }
                return
            }
            if (WEB.containsMatchIn(destination)) {
                styled({ link = LinkTarget.Web(destination) }) {
                    children(node)
                    append(WEB_MARK)
                }
            } else {
                val target = decode(destination).removeSuffix(".md")
                styled({ link = LinkTarget.Note(target) }) { children(node) }
            }
        }

        private fun wikiLink(node: WikiLink) {
            if (!node.isEmbed) {
                val shown = node.alias ?: node.target.replace("#^", " > ^").replace("#", " > ")
                styled({ link = LinkTarget.Note(node.target) }) { append(shown) }
                return
            }
            val label = node.alias ?: node.note
            if (Attachment.isImage(node.note)) {
                if (canHoldBlocks) embed { addImage(node.note, label) } else styled({ isItalic = true }) { append("[$label]") }
                return
            }
            if (!canHoldBlocks) {
                append("↳ ")
                styled({ link = LinkTarget.Note(node.target) }) { append(node.alias ?: node.target) }
                return
            }
            embed {
                val line = Inline()
                line.append("↳ ")
                line.styled({ link = LinkTarget.Note(node.target) }) { line.append(node.alias ?: node.target) }
                addText(line.text())
            }
        }

        private fun image(node: Image) {
            val label = label(node)
            when {
                canHoldBlocks -> embed { addImageOrWeb(node.destination, label) }
                REMOTE.containsMatchIn(node.destination) -> styled({ link = LinkTarget.Web(node.destination) }) { append("$label$WEB_MARK") }
                WEB.containsMatchIn(node.destination) -> styled({ isItalic = true }) { append("[$label]") }
                else -> styled({ isItalic = true }) { append("[$label]") }
            }
        }

        private fun label(image: Image) = ObsidianSyntax.plainText(image).ifEmpty { image.destination }

        private fun addImageOrWeb(destination: String, label: String) {
            if (!WEB.containsMatchIn(destination)) return addImage(decode(destination), label)
            if (!REMOTE.containsMatchIn(destination)) return addMissingImage(label)
            val line = Inline()
            line.styled({ link = LinkTarget.Web(destination) }) { line.append("$label$WEB_MARK") }
            addText(line.text())
        }

        private inline fun embed(block: () -> Unit) {
            flush()
            block()
        }

        fun tag(name: String) {
            val start = out.length
            append("#$name")
            out.setSpan(TagSpan(name), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        fun append(text: String) {
            if (text.isEmpty()) return
            val start = out.length
            out.append(text)
            val end = out.length
            val weight = if (isBold) maxOf(typography.weight, Typography.BOLD_WEIGHT) else typography.weight
            span(FontSpan(typography.textPx * scale, weight, isItalic, isMono), start, end)
            if (isStruck) span(Strike(), start, end)
            if (isHighlighted) {
                span(BackgroundColorSpan(typography.foreground), start, end)
                span(ForegroundColorSpan(typography.background), start, end)
            }
            link?.let {
                span(LinkSpan(it), start, end)
                span(Underline(isDotted = it is LinkTarget.Note && !links.exists(it.target)), start, end)
            }
        }

        private fun span(span: Any, start: Int, end: Int) = out.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        inline fun styled(change: Inline.() -> Unit, content: () -> Unit) {
            val saved = listOf(isBold, isItalic, isMono, isStruck, isHighlighted)
            val savedLink = link
            val savedScale = scale
            change()
            content()
            isBold = saved[0]
            isItalic = saved[1]
            isMono = saved[2]
            isStruck = saved[3]
            isHighlighted = saved[4]
            link = savedLink
            scale = savedScale
        }
    }

    companion object {
        private val BULLETS = listOf("•", "◦", "▪")
        private const val CODE_SCALE = 0.9f
        private const val WEB_MARK = "\u00A0↗"
        private val WEB = Regex("^[a-z][a-z0-9+.-]*:", RegexOption.IGNORE_CASE)
        private val REMOTE = Regex("^https?://", RegexOption.IGNORE_CASE)
        private val HTML_COMMENT = Regex("<!--[\\s\\S]*?-->")
        private val HTML_BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
        private val HTML_TAG = Regex("<[^>]+>")
        private fun decode(destination: String) = runCatching { URLDecoder.decode(destination.replace("+", "%2B"), "UTF-8") }.getOrDefault(destination)
    }
}
