package io.github.andreygladkov.inkmusic.library

import io.github.andreygladkov.ink.files.DocumentTree

object LibraryScan {
    /** What ExoPlayer plays on Android 11 and later; WMA and APE have no decoder there. */
    private val AUDIO = setOf("mp3", "m4a", "m4b", "aac", "flac", "ogg", "oga", "opus", "wav", "mka", "amr")
    private val PLAYLISTS = setOf("m3u", "m3u8")

    fun scan(tree: DocumentTree): Library {
        val folders = mutableListOf<String>()
        val tracks = mutableListOf<Track>()
        val playlists = mutableListOf<Playlist>()
        for (entry in tree.walk()) {
            val document = entry.document
            val extension = document.name.substringAfterLast('.', "").lowercase()
            when {
                document.isDirectory -> folders += entry.path
                extension in AUDIO -> tracks += Track(entry.path, document.id)
                extension in PLAYLISTS -> playlists += Playlist(entry.path, document.id)
            }
        }
        return Library(tree.name.orEmpty(), folders, tracks, playlists)
    }
}
