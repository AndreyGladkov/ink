package io.github.andreygladkov.ink.eink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.annotation.ColorInt
import androidx.core.graphics.createBitmap

/**
 * Icons of the pixel look, each drawn as square pixels on a grid like the face's letters, keyed by the name of the
 * drawable they stand in for. An app adds its own to [masks] at start; a drawable with no mask keeps its outline.
 */
object PixelIcons {
    const val GRID = 9

    val masks: MutableMap<String, List<String>> = mutableMapOf(
        "ic_play" to listOf(
            "..#......",
            "..##.....",
            "..###....",
            "..####...",
            "..#####..",
            "..####...",
            "..###....",
            "..##.....",
            "..#......",
        ),
        "ic_pause" to listOf(
            ".........",
            ".##...##.",
            ".##...##.",
            ".##...##.",
            ".##...##.",
            ".##...##.",
            ".##...##.",
            ".##...##.",
            ".........",
        ),
        "ic_skip_next" to listOf(
            ".........",
            ".#.....#.",
            ".##....#.",
            ".###...#.",
            ".####..#.",
            ".###...#.",
            ".##....#.",
            ".#.....#.",
            ".........",
        ),
        "ic_skip_previous" to listOf(
            ".........",
            ".#.....#.",
            ".#....##.",
            ".#...###.",
            ".#..####.",
            ".#...###.",
            ".#....##.",
            ".#.....#.",
            ".........",
        ),
        "ic_arrow_back" to listOf(
            ".........",
            "....#....",
            "...#.....",
            "..#......",
            ".#######.",
            "..#......",
            "...#.....",
            "....#....",
            ".........",
        ),
        "ic_chevron_left" to listOf(
            ".........",
            ".....#...",
            "....#....",
            "...#.....",
            "..#......",
            "...#.....",
            "....#....",
            ".....#...",
            ".........",
        ),
        "ic_chevron_right" to listOf(
            ".........",
            "...#.....",
            "....#....",
            ".....#...",
            "......#..",
            ".....#...",
            "....#....",
            "...#.....",
            ".........",
        ),
        "ic_page_up" to listOf(
            ".........",
            ".........",
            "....#....",
            "...#.#...",
            "..#...#..",
            ".#.....#.",
            ".........",
            ".........",
            ".........",
        ),
        "ic_page_down" to listOf(
            ".........",
            ".........",
            ".........",
            ".#.....#.",
            "..#...#..",
            "...#.#...",
            "....#....",
            ".........",
            ".........",
        ),
        "ic_search" to listOf(
            "..###....",
            ".#...#...",
            "#.....#..",
            "#.....#..",
            "#.....#..",
            ".#...#...",
            "..###.#..",
            ".......#.",
            "........#",
        ),
        "ic_refresh" to listOf(
            "...###...",
            ".##...#.#",
            ".#.....##",
            "#.....###",
            "#........",
            "#.......#",
            ".#.....#.",
            ".##...##.",
            "...###...",
        ),
        "ic_settings" to listOf(
            ".##......",
            "#########",
            ".##......",
            ".....##..",
            "#########",
            ".....##..",
            "..##.....",
            "#########",
            "..##.....",
        ),
        "ic_shuffle" to listOf(
            "#.....###",
            ".#.....##",
            "..#...#.#",
            "...#.#...",
            "....#....",
            "...#.#...",
            "..#...#.#",
            ".#.....##",
            "#.....###",
        ),
        "ic_repeat" to listOf(
            "......#..",
            ".#######.",
            ".#....#..",
            ".#.......",
            ".#.....#.",
            ".......#.",
            "..#....#.",
            ".#######.",
            "..#......",
        ),
        "ic_repeat_one" to listOf(
            "......#..",
            ".#######.",
            ".#....#..",
            ".#.##....",
            ".#..#..#.",
            "....#..#.",
            "..#....#.",
            ".#######.",
            "..#......",
        ),
        "ic_equalizer" to listOf(
            ".........",
            ".....#...",
            ".....#...",
            ".#...#...",
            ".#.#.#.#.",
            ".#.#.#.#.",
            ".#.#.#.#.",
            ".#.#.#.#.",
            ".........",
        ),
        "ic_queue" to listOf(
            ".........",
            "######...",
            ".........",
            "######.#.",
            ".......##",
            "####...#.",
            ".......#.",
            ".....###.",
            ".....###.",
        ),
        "ic_playlist" to listOf(
            "#######..",
            ".........",
            "#######..",
            ".........",
            "####.#...",
            ".....##..",
            "####.###.",
            ".....##..",
            ".....#...",
        ),
        "ic_backspace" to listOf(
            ".........",
            "...######",
            "..#.....#",
            ".#..#.#.#",
            "#....#..#",
            ".#..#.#.#",
            "..#.....#",
            "...######",
            ".........",
        ),
    )

    fun has(name: String) = InkPixels.isOn && name in masks

    fun render(name: String, sizePx: Int, @ColorInt color: Int): Bitmap {
        val mask = masks.getValue(name)
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            isAntiAlias = false
            this.color = color or 0xFF000000.toInt()
        }
        val cell = (sizePx / GRID).coerceAtLeast(1)
        val start = (sizePx - cell * GRID) / 2
        mask.forEachIndexed { row, line ->
            line.forEachIndexed { column, mark ->
                if (mark != '#') return@forEachIndexed
                val left = (start + column * cell).toFloat()
                val top = (start + row * cell).toFloat()
                canvas.drawRect(left, top, left + cell, top + cell, paint)
            }
        }
        bitmap.density = Bitmap.DENSITY_NONE
        return bitmap
    }
}
