package io.github.andreygladkov.inknotes.note.render

import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import kotlin.math.ceil

class Slice(val piece: Piece, val from: Int, val to: Int, val top: Int) {
    val padTop: Int get() = if (from == 0) piece.padTop else 0
    val padBottom: Int get() = if (to == piece.lineCount) piece.padBottom else 0
    val contentTop: Int get() = top + padTop - piece.lineTop(from)
    val bottom: Int get() = top + padTop + piece.lineTop(to) - piece.lineTop(from) + padBottom
}

class Page(val slices: List<Slice>) {
    val place: ReadingPlace get() = slices.firstOrNull()?.let { ReadingPlace(it.piece.blockIndex, it.piece.offsetOf(it.from)) } ?: ReadingPlace.START
}

data class ReadingPlace(val block: Int, val offset: Int) {
    override fun toString() = "$block:$offset"

    companion object {
        val START = ReadingPlace(0, 0)

        fun parse(text: String?): ReadingPlace? {
            val (block, offset) = text?.split(':')?.takeIf { it.size == 2 } ?: return null
            return ReadingPlace(block.toIntOrNull() ?: return null, offset.toIntOrNull() ?: return null)
        }
    }
}

class NoteLayout(private val blocks: List<Block>, private val typography: Typography, val width: Int, val height: Int) {
    private val paint = textPaint(typography)
    private val line = Paint().apply {
        isAntiAlias = false
        color = typography.foreground
        strokeWidth = typography.linePx.toFloat()
    }

    val pieces: List<Piece> = blocks.flatMapIndexed(::piecesOf).also(::frame)
    val pages: List<Page> = paginate()

    fun pageOf(place: ReadingPlace): Int {
        val index = pages.indexOfFirst { page ->
            page.slices.any { slice ->
                slice.piece.blockIndex == place.block && slice.piece.holds(place.offset) && slice.piece.lineOfOffset(place.offset) in slice.from until slice.to
            }
        }
        if (index >= 0) return index
        return pages.indexOfFirst { page -> page.slices.any { it.piece.blockIndex >= place.block } }.takeIf { it >= 0 } ?: pages.lastIndex.coerceAtLeast(0)
    }

    /**
     * Obsidian matches `#^id` by the block's id and `#Heading` by the heading's text, ignoring case and punctuation,
     * which it also leaves out of the links it writes. `#Outer#Inner` names a heading by its parents, so the last
     * part is tried once the whole doesn't match.
     */
    fun placeOfSection(section: String): ReadingPlace? {
        val block = listOf(section, section.substringAfterLast('#')).firstNotNullOfOrNull(::blockOfAnchor) ?: return null
        return ReadingPlace(block, 0)
    }

    private fun blockOfAnchor(fragment: String): Int? {
        val wanted = anchorKey(fragment).ifEmpty { return null }
        return blocks.indexOfFirst { block -> block.anchors.any { anchorKey(it) == wanted } }.takeIf { it >= 0 }
    }

    private fun anchorKey(anchor: String): String {
        val trimmed = anchor.trim()
        if (trimmed.startsWith('^')) return trimmed.lowercase()
        return trimmed.replace(PUNCTUATION, " ").replace(SPACES, " ").trim().lowercase()
    }

    private fun piecesOf(index: Int, block: Block): List<Piece> {
        val left = block.containers.sumOf(::leftInset)
        val contentWidth = width - left - block.containers.sumOf(::rightInset)
        val pieces = when (block) {
            is TextBlock -> listOf(textPiece(index, block, left, contentWidth))
            is ImageBlock -> listOf(ImagePiece(index, block, left, contentWidth, height - 4 * typography.framePadding))
            is RuleBlock -> listOf(RulePiece(index, block, left, contentWidth, ceil(typography.textPx).toInt(), line))
            is TableBlock -> tablePieces(index, block, left, contentWidth)
        }
        pieces.forEachIndexed { position, piece -> piece.gapBefore = if (position == 0) typography.gap(block.gap) else typography.paragraphGap }
        return pieces
    }

    private fun textPiece(index: Int, block: TextBlock, left: Int, width: Int): TextPiece {
        val marker = block.marker?.let { StaticLayout.Builder.obtain(it, 0, it.length, paint, typography.listIndent).setIncludePad(false).build() }
        val markerRight = -(typography.textPx * MARKER_GAP).toInt()
        return TextPiece(index, block, left, width, staticLayout(block.text, paint, width, typography, hyphenates = !block.isCode), marker?.let { fitted(it) }, markerRight, line)
    }

    private fun fitted(marker: StaticLayout): StaticLayout {
        val text = marker.text
        val width = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtLeast(1)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setIncludePad(false).build()
    }

    private fun tablePieces(index: Int, block: TableBlock, left: Int, width: Int): List<Piece> {
        val columns = block.rows.maxOf { it.size }
        val padding = typography.cellPadding
        val natural = IntArray(columns) { column ->
            block.rows.maxOf { row -> row.getOrNull(column)?.let { ceil(Layout.getDesiredWidth(it, paint)).toInt() } ?: 0 } + 2 * padding
        }
        if (natural.sum() + typography.linePx * (columns + 1) <= width) {
            val cells = block.rows.map { row ->
                row.mapIndexed { column, text -> staticLayout(text, paint, natural[column] - 2 * padding, typography) }
            }
            return listOf(TablePiece(index, block, left, width, cells, natural, padding, line))
        }
        val header = block.rows.first()
        var offset = 0
        return block.rows.drop(1).ifEmpty { listOf(header) }.map { row ->
            val text = if (row === header) joinRow(emptyList(), row) else joinRow(header, row)
            TextPiece(index, block, left, width, staticLayout(text, paint, width, typography), null, 0, line, offset).also { offset += text.length + 1 }
        }
    }

    private fun frame(pieces: List<Piece>) {
        pieces.forEachIndexed { index, piece ->
            val previous = pieces.getOrNull(index - 1)?.block?.containers.orEmpty()
            val next = pieces.getOrNull(index + 1)?.block?.containers.orEmpty()
            val containers = piece.block.containers
            piece.opens = containers.filter { container -> previous.none { it.id == container.id } }
            piece.closes = containers.filter { container -> next.none { it.id == container.id } }
            piece.padTop = piece.opens.count { it.kind == Container.Kind.FRAME } * typography.framePadding
            piece.padBottom = piece.closes.count { it.kind == Container.Kind.FRAME } * typography.framePadding
        }
    }

    private fun paginate(): List<Page> {
        val pages = mutableListOf<Page>()
        var current = mutableListOf<Slice>()
        var y = 0

        fun newPage() {
            val carried = current.lastOrNull()?.takeIf { current.size > 1 && (it.piece.block as? TextBlock)?.isHeading == true && it.to == it.piece.lineCount }
            if (carried != null) current.removeAt(current.lastIndex)
            pages += Page(current)
            current = mutableListOf()
            y = 0
            if (carried != null) {
                val moved = Slice(carried.piece, carried.from, carried.to, 0)
                current += moved
                y = moved.bottom
            }
        }

        /** Whether the header and the first row of [table] fit on the next page, under the heading that would go there with them. */
        fun startFitsNextPage(table: Piece): Boolean {
            val heading = current.lastOrNull()?.takeIf { (it.piece.block as? TextBlock)?.isHeading == true && it.to == it.piece.lineCount }
            val above = heading?.let { Slice(it.piece, it.from, it.to, 0).bottom + table.gapBefore } ?: 0
            val padBottom = if (table.lineCount == 2) table.padBottom else 0
            return above + table.padTop + table.lineTop(2) + padBottom <= height
        }

        for (piece in pieces) {
            var from = 0
            while (from < piece.lineCount) {
                val gap = if (current.isEmpty()) 0 else piece.gapBefore.takeIf { from == 0 } ?: 0
                val padTop = if (from == 0) piece.padTop else 0
                val available = height - y - gap - padTop
                var to = from
                while (to < piece.lineCount) {
                    val padBottom = if (to + 1 == piece.lineCount) piece.padBottom else 0
                    if (piece.lineTop(to + 1) - piece.lineTop(from) + padBottom > available) break
                    to++
                }
                val leavesHeaderAlone = piece is TablePiece && from == 0 && to == 1 && piece.lineCount > 1
                if (to == from || leavesHeaderAlone && current.isNotEmpty() && startFitsNextPage(piece)) {
                    if (current.isEmpty()) to = from + 1 else {
                        newPage()
                        continue
                    }
                }
                val slice = Slice(piece, from, to, y + gap)
                current += slice
                y = slice.bottom
                from = to
                if (from < piece.lineCount) newPage()
            }
        }
        if (current.isNotEmpty() || pages.isEmpty()) pages += Page(current)
        return pages
    }

    private fun leftInset(container: Container) = when (container.kind) {
        Container.Kind.QUOTE -> typography.quoteInset
        Container.Kind.LIST -> typography.listIndent
        Container.Kind.FRAME -> typography.framePadding
    }

    private fun rightInset(container: Container) = if (container.kind == Container.Kind.FRAME) typography.framePadding else 0

    fun leftOf(containers: List<Container>, index: Int) = containers.take(index).sumOf(::leftInset)

    fun rightOf(containers: List<Container>, index: Int) = width - containers.take(index).sumOf(::rightInset)

    private companion object {
        const val MARKER_GAP = 0.4f
        val PUNCTUATION = Regex("[^\\p{L}\\p{N}\\s]")
        val SPACES = Regex("\\s+")
    }
}
