package io.github.andreygladkov.inkmusic.library

import java.net.URLDecoder

/**
 * An M3U playlist names a track by a path relative to the playlist, or by an absolute path on the device or computer
 * it was made on, with `\` on Windows. Lines starting with `#` are comments and `#EXTINF` titles.
 */
object Playlists {
    fun tracks(library: Library, playlist: Playlist, text: String): List<Track> =
        text.lineSequence().map { it.trim().removePrefix("\uFEFF") }.filter { it.isNotEmpty() && !it.startsWith('#') }
            .mapNotNull { find(library, playlist.folder, clean(it)) }.toList()

    private fun clean(line: String): String {
        val path = line.removePrefix("file://").replace('\\', '/')
        return if ('%' in path) runCatching { URLDecoder.decode(path.replace("+", "%2B"), "UTF-8") }.getOrDefault(path) else path
    }

    private fun find(library: Library, folder: String, path: String): Track? {
        if (!path.startsWith('/') && !DRIVE.matches(path)) {
            library.track(normalize(if (folder.isEmpty()) path else "$folder/$path"))?.let { return it }
        }
        val parts = path.split('/').filter { it.isNotEmpty() }
        return parts.indices.asSequence().mapNotNull { library.track(parts.drop(it).joinToString("/")) }.firstOrNull()
    }

    private fun normalize(path: String): String {
        val parts = ArrayDeque<String>()
        for (part in path.split('/')) when (part) {
            "", "." -> Unit
            ".." -> parts.removeLastOrNull()
            else -> parts.addLast(part)
        }
        return parts.joinToString("/")
    }

    private val DRIVE = Regex("""^[A-Za-z]:/.*""")
}
