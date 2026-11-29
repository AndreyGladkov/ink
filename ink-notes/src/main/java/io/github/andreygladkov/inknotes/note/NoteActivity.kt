package io.github.andreygladkov.inknotes.note

import android.content.Context
import android.content.Intent
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.inknotes.R
import io.github.andreygladkov.inknotes.vault.Note
import io.github.andreygladkov.inknotes.vault.Vault

class NoteActivity : InkPagedActivity() {
    private val text by lazy { Vault(this).tree?.read(requireNotNull(intent.getStringExtra(EXTRA_DOCUMENT))) }

    override fun headerTitle(): String = intent.getStringExtra(EXTRA_NAME).orEmpty()

    override fun InkPagedItems.build() {
        val text = text
        if (text == null) item { InkSettings.hint(this@NoteActivity, getString(R.string.note_unreadable)) } else preformatted(text)
    }

    companion object {
        private const val EXTRA_DOCUMENT = "document"
        private const val EXTRA_NAME = "name"

        fun intent(context: Context, note: Note): Intent =
            Intent(context, NoteActivity::class.java).putExtra(EXTRA_DOCUMENT, note.documentId).putExtra(EXTRA_NAME, note.name)
    }
}
