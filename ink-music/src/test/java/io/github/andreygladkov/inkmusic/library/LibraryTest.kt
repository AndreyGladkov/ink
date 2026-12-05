package io.github.andreygladkov.inkmusic.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibraryTest {
    private val library = Library(
        "Music",
        folders = listOf("Rock", "Rock/Album 10", "Rock/Album 2", "Covers", "Empty", "Empty/Deeper"),
        tracks = listOf(
            Track("Rock/Album 2/02 B.mp3", "b"),
            Track("Rock/Album 2/01 A.mp3", "a"),
            Track("Rock/Album 10/01 C.mp3", "c"),
            Track("Rock/Single.mp3", "s"),
            Track("Loose.flac", "l"),
        ),
        playlists = listOf(Playlist("Empty/Deeper/Mix.m3u", "m")),
    )

    @Test fun foldersWithoutMusicAreHiddenAndOthersSortNaturally() {
        assertEquals(listOf("Empty", "Rock"), library.subfolders(""))
        assertEquals(listOf("Rock/Album 2", "Rock/Album 10"), library.subfolders("Rock"))
        assertFalse(library.hasFolder("Covers"))
        assertTrue(library.hasFolder("Empty/Deeper"))
    }

    @Test fun aFolderPlaysItsSubfoldersThenItsOwnTracks() {
        assertEquals(listOf("01 A", "02 B", "01 C", "Single"), library.tracksUnder("Rock").map { it.name })
        assertEquals(listOf("01 A", "02 B", "01 C", "Single", "Loose"), library.tracksUnder("").map { it.name })
    }

    @Test fun tracksAreFoundByPathWhateverTheCase() {
        assertEquals("s", library.track("rock/single.MP3")?.documentId)
        assertEquals(listOf("Mix"), library.playlistsIn("Empty/Deeper").map { it.name })
    }
}
