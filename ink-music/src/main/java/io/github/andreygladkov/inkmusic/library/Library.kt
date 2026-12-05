package io.github.andreygladkov.inkmusic.library

import io.github.andreygladkov.ink.files.NaturalOrder

data class Track(val path: String, val documentId: String) {
    val name: String get() = fileName(path)
    val folder: String get() = Library.parentOf(path)
}

data class Playlist(val path: String, val documentId: String) {
    val name: String get() = fileName(path)
    val folder: String get() = Library.parentOf(path)
}

private fun fileName(path: String) = path.substringAfterLast('/').substringBeforeLast('.')

/** Folders that hold no music, even deep down, such as one with only covers, are left out of the listing. */
data class Library(val name: String, val folders: List<String>, val tracks: List<Track>, val playlists: List<Playlist> = emptyList()) {
    private val order = NaturalOrder()
    private val shownFolders: Set<String> by lazy {
        (tracks.map { it.folder } + playlists.map { it.folder }).flatMap(::withParents).toSet()
    }
    private val tracksByPath by lazy { tracks.associateBy { it.path.lowercase() } }

    fun subfolders(folder: String): List<String> =
        folders.filter { parentOf(it) == folder && it in shownFolders }.sortedWith { a, b -> order.compare(nameOf(a), nameOf(b)) }

    fun tracksIn(folder: String): List<Track> = tracks.filter { it.folder == folder }.sortedWith { a, b -> order.compare(a.name, b.name) }

    fun playlistsIn(folder: String): List<Playlist> = playlists.filter { it.folder == folder }.sortedWith { a, b -> order.compare(a.name, b.name) }

    /** In the order the folder lists them: its subfolders first, each with everything under it, then its own tracks. */
    fun tracksUnder(folder: String): List<Track> = subfolders(folder).flatMap(::tracksUnder) + tracksIn(folder)

    fun hasFolder(folder: String) = folder.isEmpty() || folder in shownFolders

    fun playlist(path: String): Playlist? = playlists.find { it.path == path }

    fun track(path: String): Track? = tracksByPath[path.lowercase()]

    companion object {
        fun nameOf(folder: String) = folder.substringAfterLast('/')

        fun parentOf(path: String) = path.substringBeforeLast('/', "")

        private fun withParents(folder: String): List<String> =
            generateSequence(folder) { parentOf(it).takeIf { parent -> parent.isNotEmpty() } }.filter { it.isNotEmpty() }.toList()
    }
}
