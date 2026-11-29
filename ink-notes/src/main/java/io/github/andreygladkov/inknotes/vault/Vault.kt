package io.github.andreygladkov.inknotes.vault

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.andreygladkov.ink.inkPrefs

class Vault(private val context: Context) {
    private val prefs get() = context.inkPrefs()

    val tree: VaultTree? get() = prefs.getString(PREF_TREE, null)?.let { VaultTree(context.contentResolver, it.toUri()) }

    fun choose(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(uri, ACCESS)
        val previous = tree?.uri
        prefs.edit { putString(PREF_TREE, uri.toString()) }
        if (previous != null && previous != uri) runCatching { context.contentResolver.releasePersistableUriPermission(previous, ACCESS) }
    }

    private companion object {
        const val PREF_TREE = "vault_tree"
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
