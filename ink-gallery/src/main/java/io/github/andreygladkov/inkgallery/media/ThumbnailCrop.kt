package io.github.andreygladkov.inkgallery.media

import android.graphics.Color
import android.graphics.Rect
import kotlin.math.abs

/**
 * Where a thumbnail is cut from a picture along the side it is too long on: from the middle, unless the picture's
 * detail lies clearly elsewhere, as in a screenshot drawn only near its bottom. A photo, busy all over, keeps its middle.
 */
object ThumbnailCrop {
    private const val MIDDLE_IS_ENOUGH_PERCENT = 90

    /** The part of [pixels], a [width] × [height] picture, that a [cellWidth] × [cellHeight] thumbnail shows. */
    fun rect(pixels: IntArray, width: Int, height: Int, cellWidth: Int, cellHeight: Int): Rect {
        if (width.toLong() * cellHeight > height.toLong() * cellWidth) {
            val cut = (height.toLong() * cellWidth / cellHeight).toInt().coerceIn(1, width)
            val start = start(detail(pixels, width, height, byRow = false), cut)
            return Rect(start, 0, start + cut, height)
        }
        val cut = (width.toLong() * cellHeight / cellWidth).toInt().coerceIn(1, height)
        val start = start(detail(pixels, width, height, byRow = true), cut)
        return Rect(0, start, width, start + cut)
    }

    /** [lines] is the detail of each line along the long side, [side] the cut's length in lines. */
    fun start(lines: LongArray, side: Int): Int {
        val last = lines.size - side
        if (last <= 0) return 0
        val sums = LongArray(last + 1)
        sums[0] = (0 until side).sumOf { lines[it] }
        for (start in 1..last) sums[start] = sums[start - 1] + lines[start + side - 1] - lines[start - 1]
        val middle = last / 2
        val best = sums.indices.maxWith(compareBy<Int> { sums[it] }.thenBy { -abs(it - middle) })
        return if (sums[middle] * 100 >= sums[best] * MIDDLE_IS_ENOUGH_PERCENT) middle else best
    }

    /** How much the brightness changes from each pixel to the ones before it, summed per row, or per column if not [byRow]. */
    private fun detail(pixels: IntArray, width: Int, height: Int, byRow: Boolean): LongArray {
        val lines = LongArray(if (byRow) height else width)
        for (y in 0 until height) for (x in 0 until width) {
            val here = brightness(pixels[y * width + x])
            val left = if (x > 0) abs(here - brightness(pixels[y * width + x - 1])) else 0
            val above = if (y > 0) abs(here - brightness(pixels[(y - 1) * width + x])) else 0
            lines[if (byRow) y else x] += (left + above).toLong()
        }
        return lines
    }

    private fun brightness(color: Int) = (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000
}
