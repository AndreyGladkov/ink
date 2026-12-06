package io.github.andreygladkov.inkmusic.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.inkPrefs

class MusicFolder(private val context: Context) {
    private val prefs get() = context.inkPrefs()

    val tree: DocumentTree? get() = prefs.getString(PREF_TREE, null)?.let { DocumentTree(context.contentResolver, it.toUri()) }

    fun choose(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val previous = tree?.uri
        prefs.edit { putString(PREF_TREE, uri.toString()) }
        if (previous != null && previous != uri) runCatching { context.contentResolver.releasePersistableUriPermission(previous, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private companion object {
        const val PREF_TREE = "music_tree"
    }
}
