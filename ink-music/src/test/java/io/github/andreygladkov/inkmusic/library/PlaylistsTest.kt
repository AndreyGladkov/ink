package io.github.andreygladkov.inkmusic.library

import kotlin.test.Test
import kotlin.test.assertEquals

class PlaylistsTest {
    private val library = Library(
        "Music",
        folders = listOf("Lists", "Rock", "Rock/Live"),
        tracks = listOf(Track("Rock/One.mp3", "1"), Track("Rock/Live/Two Words.mp3", "2"), Track("Lists/Three.mp3", "3")),
    )
    private val playlist = Playlist("Lists/Mix.m3u", "m")

    private fun tracks(text: String) = Playlists.tracks(library, playlist, text).map { it.documentId }

    @Test fun relativePathsAreReadFromThePlaylistsFolder() {
        assertEquals(listOf("3", "1", "2"), tracks("#EXTM3U\n#EXTINF:123,Three\nThree.mp3\n../Rock/One.mp3\n\n../Rock/Live/Two%20Words.mp3\n"))
    }

    @Test fun absolutePathsFromOtherDevicesFindTheTrackByItsEnd() {
        assertEquals(listOf("1", "2"), tracks("/storage/emulated/0/Music/Rock/One.mp3\r\nC:\\Users\\me\\Music\\Rock\\Live\\Two Words.mp3\r\n"))
    }

    @Test fun missingTracksAreLeftOut() {
        assertEquals(listOf("1"), tracks("Gone.mp3\n../Rock/One.mp3\nhttp://radio.example/stream\n"))
    }
}
