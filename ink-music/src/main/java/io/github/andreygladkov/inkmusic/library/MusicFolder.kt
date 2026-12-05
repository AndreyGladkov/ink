package io.github.andreygladkov.inkmusic.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.inkPrefs

class MusicFolder(private val context: Context, private val kind: Kind = Kind.MUSIC) {
    enum class Kind(internal val pref: String) {
        MUSIC("music_tree"),
        BOOKS("books_tree"),
    }

    private val prefs get() = context.inkPrefs()

    val tree: DocumentTree? get() = uri(kind)?.let { DocumentTree(context.contentResolver, it) }

    /** The folder given up keeps its access while the other kind still uses it. */
    fun choose(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val previous = uri(kind)
        prefs.edit { putString(kind.pref, uri.toString()) }
        val isShared = Kind.entries.any { it != kind && uri(it) == previous }
        if (previous != null && previous != uri && !isShared) {
            runCatching { context.contentResolver.releasePersistableUriPermission(previous, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    private fun uri(kind: Kind): Uri? = prefs.getString(kind.pref, null)?.toUri()
}
