package io.github.andreygladkov.inknotes.note.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import io.github.andreygladkov.ink.eink.StemFit
import kotlin.math.roundToInt

sealed interface Hit {
    data class Link(val target: LinkTarget) : Hit
    data class Image(val documentId: String) : Hit
    data class Tag(val name: String) : Hit
    data class Check(val task: Task) : Hit
}

abstract class Piece(val blockIndex: Int, val block: Block, val left: Int, val width: Int) {
    var gapBefore = 0
    var padTop = 0
    var padBottom = 0
    var opens: List<Container> = emptyList()
    var closes: List<Container> = emptyList()

    abstract val lineCount: Int

    /** [lineTop] of [lineCount] is the height of the whole piece. */
    abstract fun lineTop(line: Int): Int

    abstract fun draw(canvas: Canvas, from: Int, to: Int)

    open fun hit(x: Int, y: Int): Hit? = null

    /** Where line [line] starts within the block, kept across text sizes to find the reading place again. */
    open fun offsetOf(line: Int): Int = 0

    open fun lineOfOffset(offset: Int): Int = 0

    open fun holds(offset: Int): Boolean = true

    val height: Int get() = lineTop(lineCount)
}

class TextPiece(
    blockIndex: Int, block: Block, left: Int, width: Int,
    private val layout: StaticLayout,
    private val marker: StaticLayout?,
    private val markerRight: Int,
    private val line: Paint,
    private val baseOffset: Int = 0,
) : Piece(blockIndex, block, left, width) {
    override val lineCount: Int get() = layout.lineCount

    override fun lineTop(line: Int) = layout.getLineTop(line)

    override fun draw(canvas: Canvas, from: Int, to: Int) {
        canvas.withClip(-left, layout.getLineTop(from), width, layout.getLineTop(to)) {
            layout.draw(this)
            drawDecorations(this, layout, from, to, line)
            if (marker != null && from == 0) {
                withTranslation((markerRight - marker.width).toFloat(), (layout.getLineBaseline(0) - marker.getLineBaseline(0)).toFloat()) { marker.draw(this) }
            }
        }
    }

    override fun hit(x: Int, y: Int): Hit? {
        val line = layout.getLineForVertical(y)
        val task = (block as? TextBlock)?.task
        if (task != null && marker != null && line == 0) {
            val slop = marker.height / 2
            if (x in markerRight - marker.width - slop..markerRight + slop) return Hit.Check(task)
        }
        val text = layout.text as? Spanned ?: return null
        if (x < layout.getLineLeft(line) || x > layout.getLineRight(line)) return null
        val offset = layout.getOffsetForHorizontal(line, x.toFloat())
        val end = (offset + 1).coerceAtMost(text.length)
        text.getSpans(offset, end, LinkSpan::class.java).firstOrNull()?.let { return Hit.Link(it.target) }
        return text.getSpans(offset, end, TagSpan::class.java).firstOrNull()?.let { Hit.Tag(it.name) }
    }

    override fun offsetOf(line: Int) = baseOffset + layout.getLineStart(line)

    override fun lineOfOffset(offset: Int) = layout.getLineForOffset((offset - baseOffset).coerceIn(0, layout.text.length))

    override fun holds(offset: Int) = offset - baseOffset in 0..layout.text.length
}

class ImagePiece(blockIndex: Int, block: ImageBlock, left: Int, width: Int, maxHeight: Int) : Piece(blockIndex, block, left, width) {
    private val bitmap: Bitmap = block.bitmap
    private val documentId = block.documentId
    private val drawnWidth: Int
    private val drawnHeight: Int

    init {
        val scale = minOf(1f, width.toFloat() / bitmap.width, maxHeight.toFloat() / bitmap.height)
        drawnWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        drawnHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    }

    override val lineCount = 1

    override fun lineTop(line: Int) = if (line == 0) 0 else drawnHeight

    override fun draw(canvas: Canvas, from: Int, to: Int) {
        canvas.drawBitmap(bitmap, null, Rect(0, 0, drawnWidth, drawnHeight), PAINT)
    }

    override fun hit(x: Int, y: Int): Hit? = if (x in 0..drawnWidth) Hit.Image(documentId) else null

    private companion object {
        val PAINT = Paint(Paint.FILTER_BITMAP_FLAG)
    }
}

class RulePiece(blockIndex: Int, block: Block, left: Int, width: Int, private val heightPx: Int, private val line: Paint) :
    Piece(blockIndex, block, left, width) {
    override val lineCount = 1

    override fun lineTop(line: Int) = if (line == 0) 0 else heightPx

    override fun draw(canvas: Canvas, from: Int, to: Int) {
        val y = heightPx / 2f
        canvas.drawRect(0f, y - line.strokeWidth / 2, width.toFloat(), y + line.strokeWidth / 2, line)
    }
}

class TablePiece(
    blockIndex: Int, block: Block, left: Int, width: Int,
    private val cells: List<List<StaticLayout>>,
    private val columnWidths: IntArray,
    private val padding: Int,
    private val line: Paint,
) : Piece(blockIndex, block, left, width) {
    private val linePx = line.strokeWidth.roundToInt()
    private val rowTops: IntArray = IntArray(cells.size + 1).also { tops ->
        cells.forEachIndexed { index, row -> tops[index + 1] = tops[index] + linePx + 2 * padding + row.maxOf { it.height } }
    }

    override val lineCount: Int get() = cells.size

    override fun lineTop(line: Int) = if (line == cells.size) rowTops[line] + linePx else rowTops[line]

    override fun offsetOf(line: Int) = line

    override fun lineOfOffset(offset: Int) = offset.coerceIn(0, cells.lastIndex)

    override fun draw(canvas: Canvas, from: Int, to: Int) {
        val tableWidth = columnWidths.sum() + linePx * (columnWidths.size + 1)
        for (row in from until to) {
            val top = rowTops[row]
            val bottom = rowTops[row + 1]
            canvas.drawRect(0f, top.toFloat(), tableWidth.toFloat(), (top + linePx).toFloat(), line)
            var x = 0
            for (column in columnWidths.indices) {
                canvas.drawRect(x.toFloat(), top.toFloat(), (x + linePx).toFloat(), (bottom + linePx).toFloat(), line)
                cells[row].getOrNull(column)?.let { cell ->
                    canvas.withTranslation((x + linePx + padding).toFloat(), (top + linePx + padding).toFloat()) { cell.draw(this) }
                }
                x += linePx + columnWidths[column]
            }
            canvas.drawRect(x.toFloat(), top.toFloat(), (x + linePx).toFloat(), (bottom + linePx).toFloat(), line)
            if (row == to - 1) canvas.drawRect(0f, bottom.toFloat(), tableWidth.toFloat(), (bottom + linePx).toFloat(), line)
        }
    }

    override fun hit(x: Int, y: Int): Hit? {
        val row = (0 until cells.size).lastOrNull { rowTops[it] <= y } ?: return null
        var cellLeft = 0
        for (column in columnWidths.indices) {
            val cellRight = cellLeft + linePx + columnWidths[column]
            if (x in cellLeft until cellRight) {
                val cell = cells[row].getOrNull(column) ?: return null
                val text = cell.text as? Spanned ?: return null
                val localY = y - rowTops[row] - linePx - padding
                val localX = x - cellLeft - linePx - padding
                if (localY < 0 || localY > cell.height) return null
                val offset = cell.getOffsetForHorizontal(cell.getLineForVertical(localY), localX.toFloat())
                return text.getSpans(offset, (offset + 1).coerceAtMost(text.length), LinkSpan::class.java).firstOrNull()?.let { Hit.Link(it.target) }
            }
            cellLeft = cellRight
        }
        return null
    }
}

private fun drawDecorations(canvas: Canvas, layout: Layout, from: Int, to: Int, paint: Paint) {
    val text = layout.text as? Spanned ?: return
    val start = layout.getLineStart(from)
    val end = layout.getLineEnd(to - 1)
    val thickness = (layout.paint.textSize / DECORATION_PER_TEXT).roundToInt().coerceAtLeast(1)
    for (span in text.getSpans(start, end, Any::class.java)) {
        if (span !is Underline && span !is Strike) continue
        val spanStart = text.getSpanStart(span)
        val spanEnd = text.getSpanEnd(span)
        for (line in layout.getLineForOffset(maxOf(spanStart, start))..layout.getLineForOffset(minOf(spanEnd, end))) {
            if (line !in from until to) continue
            val lineStart = maxOf(spanStart, layout.getLineStart(line))
            val lineEnd = minOf(spanEnd, layout.getLineVisibleEnd(line))
            if (lineEnd <= lineStart) continue
            val left = layout.getPrimaryHorizontal(lineStart).roundToInt()
            val right = if (lineEnd >= layout.getLineVisibleEnd(line)) layout.getLineRight(line).roundToInt() else layout.getPrimaryHorizontal(lineEnd).roundToInt()
            val baseline = layout.getLineBaseline(line)
            val top = if (span is Underline) baseline + thickness else baseline - (layout.getLineDescent(line) - layout.getLineAscent(line)) * STRIKE_HEIGHT / 100
            if (span is Underline && span.isDotted) {
                for (dash in left until right step thickness * DOT_PERIOD) {
                    canvas.drawRect(dash.toFloat(), top.toFloat(), minOf(dash + thickness * 2, right).toFloat(), (top + thickness).toFloat(), paint)
                }
            } else {
                canvas.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), (top + thickness).toFloat(), paint)
            }
        }
    }
}

private const val DECORATION_PER_TEXT = 16f
private const val STRIKE_HEIGHT = 30
private const val DOT_PERIOD = 4

fun textPaint(typography: Typography) = TextPaint().apply {
    isAntiAlias = false
    color = typography.foreground
    textSize = typography.textPx
    typeface = StemFit.typeface(typography.textPx, typography.weight)
}

fun staticLayout(text: CharSequence, paint: TextPaint, width: Int, typography: Typography, hyphenates: Boolean = true): StaticLayout =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
        .setIncludePad(false)
        .setLineSpacing(0f, typography.lineSpacing)
        .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
        .setHyphenationFrequency(if (hyphenates) Layout.HYPHENATION_FREQUENCY_NORMAL else Layout.HYPHENATION_FREQUENCY_NONE)
        .build()

fun joinRow(header: List<CharSequence>, row: List<CharSequence>): CharSequence {
    val text = SpannableStringBuilder()
    row.forEachIndexed { index, cell ->
        if (index > 0) text.append('\n')
        header.getOrNull(index)?.takeIf { it.isNotBlank() }?.let { text.append(it).append(": ") }
        text.append(cell)
    }
    return text
}
