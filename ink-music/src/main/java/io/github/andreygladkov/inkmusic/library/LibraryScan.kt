package io.github.andreygladkov.inkmusic.library

import io.github.andreygladkov.ink.files.DocumentTree
import java.util.concurrent.Executors

object LibraryScan {
    /** What ExoPlayer plays on Android 11 and later; WMA and APE have no decoder there. */
    private val AUDIO = setOf("mp3", "m4a", "m4b", "aac", "flac", "ogg", "oga", "opus", "wav", "mka", "amr")
    private val PLAYLISTS = setOf("m3u", "m3u8")
    private val COVER = Regex("(?i)(cover|folder|front|albumart\\w*)\\.(jpe?g|png)")
    private const val LISTERS = 4
    private val lister = Executors.newFixedThreadPool(LISTERS)

    fun scan(tree: DocumentTree): Library {
        val folders = mutableListOf<String>()
        val tracks = mutableListOf<Track>()
        val playlists = mutableListOf<Playlist>()
        val covers = HashMap<String, String>()
        val folderDates = hashMapOf(tree.rootId to (tree.modified(tree.rootId) ?: 0L))
        for (entry in tree.walk(lister)) {
            val document = entry.document
            val extension = document.name.substringAfterLast('.', "").lowercase()
            when {
                document.isDirectory -> {
                    folders += entry.path
                    folderDates[document.id] = document.modified
                }
                extension in AUDIO -> tracks += Track(entry.path, document.id, document.modified, document.size)
                extension in PLAYLISTS -> playlists += Playlist(entry.path, document.id)
                COVER.matches(document.name) -> covers.putIfAbsent(Library.parentOf(entry.path), document.id)
            }
        }
        return Library(tree.name.orEmpty(), folders, tracks, playlists, covers, folderDates)
    }

    /**
     * Whether files or folders were added, removed or renamed since [library] was read, told by the dates of its
     * folders alone, so no folder is listed. A file rewritten in place, as by a tag editor, leaves them as they were.
     */
    fun hasChanged(tree: DocumentTree, library: Library): Boolean =
        tree.rootId !in library.folderDates || library.folderDates.any { (id, date) -> tree.modified(id) != date }
}
