package io.github.andreygladkov.inkmusic.library

import io.github.andreygladkov.ink.files.NaturalOrder

/** [artist] is null when the tracks name nobody, or name several artists and no album artist ([isVarious]). */
class Album(val key: String, val title: String, val artist: String?, val isVarious: Boolean, val tracks: List<Track>)

class Artist(val name: String, val albums: List<Album>) {
    val tracks: List<Track> get() = albums.flatMap { it.tracks }
}

/**
 * Albums and artists as the tags tell them. A track without an album tag belongs to its folder's album, named after
 * the folder. Albums are told apart by album artist, or by folder where there is none, so two albums that share a
 * title stay apart; a disc folder such as `CD2` counts as its parent.
 */
class Catalog(val library: Library, private val tags: Map<String, Tags>) {
    private val order = NaturalOrder()

    val albums: List<Album> = library.tracks.groupBy(::albumKey).map { (key, tracks) -> album(key, tracks) }
        .sortedWith { a, b -> order.compare(a.title, b.title) }

    val artists: List<Artist> = albums.filter { it.artist != null }.groupBy { it.artist!!.lowercase() }.values
        .map { albums -> Artist(albums.first().artist!!, albums) }
        .sortedWith { a, b -> order.compare(a.name, b.name) }

    private val albumsByKey = albums.associateBy { it.key }
    private val albumsByTrack = albums.flatMap { album -> album.tracks.map { it.path to album } }.toMap()

    fun tags(track: Track): Tags? = tags[track.path]

    fun title(track: Track): String = tags[track.path]?.title ?: track.name

    fun artistOf(track: Track): String? = tags[track.path]?.let { it.artist ?: it.albumArtist }

    fun album(key: String): Album? = albumsByKey[key]

    fun albumOf(track: Track): Album? = albumsByTrack[track.path]

    fun artist(name: String): Artist? = artists.find { it.name.equals(name, ignoreCase = true) }

    private fun albumKey(track: Track): String {
        val tags = tags[track.path]
        val title = albumTitle(track).lowercase()
        return tags?.albumArtist?.let { "artist:${it.lowercase()}/$title" } ?: "folder:${albumFolder(track.folder)}/$title"
    }

    private fun albumTitle(track: Track): String =
        tags[track.path]?.album ?: albumFolder(track.folder).let { if (it.isEmpty()) library.name else Library.nameOf(it) }

    private fun album(key: String, tracks: List<Track>): Album {
        val sorted = tracks.sortedWith(
            compareBy<Track>({ tags[it.path]?.discNumber ?: 0 }, { tags[it.path]?.trackNumber ?: Int.MAX_VALUE })
                .thenComparator { a, b -> order.compare(a.name, b.name) },
        )
        val albumArtist = tracks.firstNotNullOfOrNull { tags[it.path]?.albumArtist }
        val artists = tracks.mapNotNull { tags[it.path]?.artist }.distinctBy { it.lowercase() }
        val artist = albumArtist ?: artists.singleOrNull()
        return Album(key, albumTitle(sorted.first()), artist, artist == null && artists.size > 1, sorted)
    }

    private fun albumFolder(folder: String): String = if (DISC.matches(Library.nameOf(folder))) Library.parentOf(folder) else folder

    companion object {
        private val DISC = Regex("""(?i)(cd|disc|disk|диск)\s*\d+""")
        private var last: Catalog? = null

        /** The same catalog until the library or its tags change; read on the main thread only. */
        fun of(library: Library, tags: Map<String, Tags>): Catalog =
            last?.takeIf { it.library === library && it.tags === tags } ?: Catalog(library, tags).also { last = it }
    }
}
