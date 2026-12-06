package io.github.andreygladkov.inkmusic.library

import io.github.andreygladkov.ink.search.SearchQuery

object MusicSearch {
    class Found(val artists: List<Artist>, val albums: List<Album>, val tracks: List<Track>) {
        val isEmpty: Boolean get() = artists.isEmpty() && albums.isEmpty() && tracks.isEmpty()
    }

    /** A track is found by its title, artist, album or file name, every word of the query matching one of them. */
    fun find(text: String, catalog: Catalog): Found {
        val query = SearchQuery(text)
        if (query.isEmpty) return Found(emptyList(), emptyList(), emptyList())
        fun matches(vararg words: String?) = query.matches(words.filterNotNull().flatMap(SearchQuery::tokens))
        return Found(
            artists = catalog.artists.filter { matches(it.name) },
            albums = catalog.albums.filter { matches(it.title, it.artist) },
            tracks = catalog.albums.flatMap { it.tracks }.filter { track ->
                val tags = catalog.tags(track)
                matches(catalog.title(track), tags?.artist, tags?.albumArtist, tags?.album, track.name)
            },
        )
    }
}
