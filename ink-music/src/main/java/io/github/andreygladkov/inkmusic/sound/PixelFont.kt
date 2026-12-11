package io.github.andreygladkov.inkmusic.sound

import android.graphics.Canvas
import android.graphics.Paint

/** A 5×7 dot font with only the characters the equalizer panel writes. */
object PixelFont {
    const val COLUMNS = 5
    const val ROWS = 7
    private const val ADVANCE = COLUMNS + 1

    private val GLYPHS: Map<Char, IntArray> = mapOf(
        '0' to rows("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
        '1' to rows("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to rows("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
        '3' to rows("11111", "00010", "00100", "00010", "00001", "10001", "01110"),
        '4' to rows("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to rows("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to rows("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
        '7' to rows("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to rows("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to rows("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        'k' to rows("10000", "10000", "10010", "10100", "11000", "10100", "10010"),
        '.' to rows("00000", "00000", "00000", "00000", "00000", "01100", "01100"),
        '+' to rows("00000", "00100", "00100", "11111", "00100", "00100", "00000"),
        '−' to rows("00000", "00000", "00000", "11111", "00000", "00000", "00000"),
        'E' to rows("11111", "10000", "10000", "11110", "10000", "10000", "11111"),
        'Q' to rows("01110", "10001", "10001", "10001", "10101", "10010", "01101"),
    )

    fun width(text: String, dot: Int) = (text.length * ADVANCE - 1) * dot

    fun draw(canvas: Canvas, text: String, left: Float, top: Float, dot: Int, paint: Paint) {
        text.forEachIndexed { index, char ->
            val glyph = GLYPHS[char] ?: return@forEachIndexed
            val x = left + index * ADVANCE * dot
            glyph.forEachIndexed { row, bits ->
                for (column in 0 until COLUMNS) {
                    if (bits shr (COLUMNS - 1 - column) and 1 == 1) {
                        canvas.drawRect(x + column * dot, top + row * dot, x + (column + 1) * dot, top + (row + 1) * dot, paint)
                    }
                }
            }
        }
    }

    private fun rows(vararg lines: String) = IntArray(lines.size) { lines[it].toInt(2) }
}
