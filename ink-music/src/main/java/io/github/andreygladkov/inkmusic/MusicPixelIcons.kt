package io.github.andreygladkov.inkmusic

import io.github.andreygladkov.ink.eink.PixelIcons

object MusicPixelIcons {
    fun register() {
        PixelIcons.masks += mapOf(
            "ic_tab_folders" to listOf(
                ".........",
                "####.....",
                "#...#####",
                "#########",
                "#.......#",
                "#.......#",
                "#.......#",
                "#########",
                ".........",
            ),
            "ic_tab_artists" to listOf(
                "...###...",
                "..#####..",
                "..#####..",
                "...###...",
                ".........",
                ".#######.",
                "#########",
                "#########",
                ".........",
            ),
            "ic_tab_albums" to listOf(
                "...###...",
                ".##...##.",
                ".#.....#.",
                "#.......#",
                "#...#...#",
                "#.......#",
                ".#.....#.",
                ".##...##.",
                "...###...",
            ),
            "ic_tab_books" to listOf(
                ".#######.",
                ".#.##..#.",
                ".#.##..#.",
                ".#.#.#.#.",
                ".#.....#.",
                ".#.....#.",
                ".#.....#.",
                ".#######.",
                ".........",
            ),
        )
    }
}
