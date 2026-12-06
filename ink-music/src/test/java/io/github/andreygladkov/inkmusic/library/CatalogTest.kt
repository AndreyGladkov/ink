package io.github.andreygladkov.inkmusic.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CatalogTest {
    private fun track(path: String) = Track(path, path)

    @Test fun albumsListTheirTracksByDiscAndNumber() {
        val tracks = listOf("Lake/b.mp3", "Lake/a.mp3", "Lake/c.mp3", "Lake/bonus.mp3").map(::track)
        val tags = mapOf(
            "Lake/a.mp3" to Tags(title = "Second", artist = "Swan", album = "Lake", trackNumber = 2, discNumber = 1),
            "Lake/b.mp3" to Tags(title = "First", artist = "Swan", album = "Lake", trackNumber = 1, discNumber = 1),
            "Lake/c.mp3" to Tags(title = "Opening", artist = "Swan", album = "Lake", trackNumber = 1, discNumber = 2),
            "Lake/bonus.mp3" to Tags(artist = "Swan", album = "Lake"),
        )
        val album = Catalog(Library("Music", listOf("Lake"), tracks), tags).albums.single()
        assertEquals("Lake", album.title)
        assertEquals("Swan", album.artist)
        assertEquals(listOf("Lake/bonus.mp3", "Lake/b.mp3", "Lake/a.mp3", "Lake/c.mp3"), album.tracks.map { it.path })
    }

    @Test fun untaggedTracksMakeAnAlbumOfTheirFolderAndDiscFoldersJoinTheirParent() {
        val tracks = listOf("Rock/Live/CD1/01.mp3", "Rock/Live/CD2/01.mp3", "Rock/Studio/01.mp3", "Loose.mp3").map(::track)
        val catalog = Catalog(Library("Music", emptyList(), tracks), emptyMap())
        assertEquals(listOf("Live", "Music", "Studio"), catalog.albums.map { it.title })
        assertEquals(listOf("Rock/Live/CD1/01.mp3", "Rock/Live/CD2/01.mp3"), catalog.albums.first().tracks.map { it.path })
        assertNull(catalog.albums.first().artist)
        assertFalse(catalog.albums.first().isVarious)
        assertTrue(catalog.artists.isEmpty())
        assertEquals("01", catalog.title(tracks.first()))
    }

    @Test fun albumsOfOneTitleStayApartByAlbumArtistOrFolder() {
        val tracks = listOf("A/1.mp3", "B/1.mp3", "C/1.mp3", "D/1.mp3").map(::track)
        val tags = mapOf(
            "A/1.mp3" to Tags(album = "Greatest Hits", albumArtist = "Queen"),
            "B/1.mp3" to Tags(album = "Greatest Hits", albumArtist = "ABBA"),
            "C/1.mp3" to Tags(album = "Greatest Hits", artist = "Sting"),
            "D/1.mp3" to Tags(album = "Greatest Hits", albumArtist = "queen"),
        )
        val catalog = Catalog(Library("Music", emptyList(), tracks), tags)
        assertEquals(3, catalog.albums.size)
        assertEquals(listOf("ABBA", "Queen", "Sting"), catalog.artists.map { it.name })
        assertEquals(listOf("A/1.mp3", "D/1.mp3"), catalog.artist("QUEEN")!!.tracks.map { it.path })
    }

    @Test fun anAlbumOfSeveralArtistsWithoutAnAlbumArtistIsVarious() {
        val tracks = listOf("Mix/1.mp3", "Mix/2.mp3").map(::track)
        val tags = mapOf("Mix/1.mp3" to Tags(artist = "Sting", album = "Mix"), "Mix/2.mp3" to Tags(artist = "Adele", album = "Mix"))
        val catalog = Catalog(Library("Music", emptyList(), tracks), tags)
        val album = catalog.albums.single()
        assertNull(album.artist)
        assertTrue(album.isVarious)
        assertEquals("Adele", catalog.artistOf(tracks[1]))
        assertSame(album, catalog.album(album.key))
        assertSame(album, catalog.albumOf(tracks[0]))
    }

    @Test fun theSameLibraryAndTagsGiveTheSameCatalog() {
        val library = Library("Music", emptyList(), listOf(track("a.mp3")))
        val tags = emptyMap<String, Tags>()
        assertSame(Catalog.of(library, tags), Catalog.of(library, tags))
    }
}
