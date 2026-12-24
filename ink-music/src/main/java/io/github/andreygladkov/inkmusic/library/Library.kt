package io.github.andreygladkov.inkmusic.library

import io.github.andreygladkov.ink.files.NaturalOrder

data class Track(val path: String, val documentId: String, val modified: Long = 0, val size: Long = 0) {
    val name: String get() = fileName(path)
    val folder: String get() = Library.parentOf(path)
}

data class Playlist(val path: String, val documentId: String) {
    val name: String get() = fileName(path)
    val folder: String get() = Library.parentOf(path)
}

private fun fileName(path: String) = path.substringAfterLast('/').substringBeforeLast('.')

/**
 * Folders that hold no music, even deep down, such as one with only covers, are left out of the listing.
 * [folderDates] tells when each folder, the root too, was last changed, by its document id.
 */
data class Library(
    val name: String,
    val folders: List<String>,
    val tracks: List<Track>,
    val playlists: List<Playlist> = emptyList(),
    val covers: Map<String, String> = emptyMap(),
    val folderDates: Map<String, Long> = emptyMap(),
) {
    private val order = NaturalOrder()
    private val shownFolders: Set<String> by lazy {
        (tracks.map { it.folder } + playlists.map { it.folder }).flatMap(::withParents).toSet()
    }
    private val tracksByPath by lazy { tracks.associateBy { it.path.lowercase() } }
    private val subfoldersByParent by lazy {
        folders.filter { it in shownFolders }.groupBy(::parentOf).mapValues { (_, list) -> list.sortedWith { a, b -> order.compare(nameOf(a), nameOf(b)) } }
    }
    private val tracksByFolder by lazy { tracks.groupBy { it.folder }.mapValues { (_, list) -> list.sortedWith { a, b -> order.compare(a.name, b.name) } } }
    private val playlistsByFolder by lazy { playlists.groupBy { it.folder }.mapValues { (_, list) -> list.sortedWith { a, b -> order.compare(a.name, b.name) } } }

    fun subfolders(folder: String): List<String> = subfoldersByParent[folder].orEmpty()

    fun tracksIn(folder: String): List<Track> = tracksByFolder[folder].orEmpty()

    fun playlistsIn(folder: String): List<Playlist> = playlistsByFolder[folder].orEmpty()

    /** In the order the folder lists them: its subfolders first, each with everything under it, then its own tracks. */
    fun tracksUnder(folder: String): List<Track> = buildList { addTracksUnder(folder) }

    private fun MutableList<Track>.addTracksUnder(folder: String) {
        subfolders(folder).forEach { addTracksUnder(it) }
        addAll(tracksIn(folder))
    }

    fun hasFolder(folder: String) = folder.isEmpty() || folder in shownFolders

    fun playlist(path: String): Playlist? = playlists.find { it.path == path }

    fun track(path: String): Track? = tracksByPath[path.lowercase()]

    /** A disc folder such as `CD2` usually keeps its album's cover one level up. */
    fun cover(folder: String): String? = covers[folder] ?: covers[parentOf(folder)].takeIf { folder.isNotEmpty() }

    companion object {
        fun nameOf(folder: String) = folder.substringAfterLast('/')

        fun parentOf(path: String) = path.substringBeforeLast('/', "")

        private fun withParents(folder: String): List<String> =
            generateSequence(folder) { parentOf(it).takeIf { parent -> parent.isNotEmpty() } }.filter { it.isNotEmpty() }.toList()
    }
}
