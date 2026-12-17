package io.github.andreygladkov.inkgallery.media

import android.graphics.Color
import kotlin.math.abs

/**
 * Where a thumbnail's square is cut along a picture's long side: from the middle, unless the picture's detail lies
 * clearly elsewhere, as in a screenshot drawn only near its bottom. A photo, busy all over, keeps its middle.
 */
object SquareCrop {
    private const val MIDDLE_IS_ENOUGH_PERCENT = 90

    /** [pixels] is a [width] × [height] picture; returns how far into its long side the square starts. */
    fun start(pixels: IntArray, width: Int, height: Int): Int {
        val tall = height > width
        return start(detail(pixels, width, height, tall), if (tall) width else height)
    }

    /** [lines] is the detail of each line across the long side, [side] the square's length in lines. */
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
