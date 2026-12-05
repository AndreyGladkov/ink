package io.github.andreygladkov.inkmusic.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MusicSearchTest {
    private val tracks = listOf("Kino/01.mp3", "Kino/02.mp3", "Other/Ёлка.mp3").map { Track(it, it) }
    private val catalog = Catalog(Library("Music", emptyList(), tracks), mapOf(
        "Kino/01.mp3" to Tags(title = "Группа крови", artist = "Кино", album = "Группа крови"),
        "Kino/02.mp3" to Tags(title = "Закрой за мной дверь", artist = "Кино", album = "Группа крови"),
    ))

    @Test fun findsArtistsAlbumsAndTracksByWordPrefixes() {
        val found = MusicSearch.find("кин", catalog)
        assertEquals(listOf("Кино"), found.artists.map { it.name })
        assertEquals(listOf("Группа крови"), found.albums.map { it.title })
        assertEquals(listOf("Kino/01.mp3", "Kino/02.mp3"), found.tracks.map { it.path })
    }

    @Test fun everyWordMustMatchSomethingAndFileNamesCount() {
        assertEquals(listOf("Kino/02.mp3"), MusicSearch.find("дверь кино", catalog).tracks.map { it.path })
        assertEquals(listOf("Other/Ёлка.mp3"), MusicSearch.find("елка", catalog).tracks.map { it.path })
        assertTrue(MusicSearch.find("", catalog).isEmpty)
        assertTrue(MusicSearch.find("битлз", catalog).isEmpty)
    }
}
