package io.github.andreygladkov.inknotes.vault

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.FileNotFoundException

class VaultTree(private val resolver: ContentResolver, val uri: Uri) {
    private class Child(val id: String, val name: String, val isDirectory: Boolean, val modified: Long)

    private val rootId get() = DocumentsContract.getTreeDocumentId(uri)

    val isGranted: Boolean get() = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }

    /** Folders and files whose names start with a dot, like .obsidian and .trash, are left out as Obsidian does. */
    fun listing(): Listing {
        val folders = mutableListOf<String>()
        val notes = mutableListOf<Note>()
        val pending = ArrayDeque(listOf(rootId to ""))
        while (pending.isNotEmpty()) {
            val (id, path) = pending.removeFirst()
            // A sync can remove a subfolder between listing its parent and listing it; only the root must be readable.
            val listed = if (path.isEmpty()) children(id) else runCatching { children(id) }.getOrNull() ?: continue
            for (child in listed) {
                if (child.name.startsWith('.')) continue
                val childPath = if (path.isEmpty()) child.name else "$path/${child.name}"
                if (child.isDirectory) {
                    folders += childPath
                    pending += child.id to childPath
                } else if (child.name.endsWith(Note.EXTENSION)) {
                    notes += Note(childPath, child.id, child.modified)
                }
            }
        }
        return Listing(name.orEmpty(), folders, notes)
    }

    fun read(documentId: String): String? = runCatching {
        resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(uri, documentId))?.use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrNull()

    val name: String?
        get() = runCatching {
            val root = DocumentsContract.buildDocumentUriUsingTree(uri, rootId)
            resolver.query(root, arrayOf(Document.COLUMN_DISPLAY_NAME), null as Bundle?, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()

    private fun children(id: String): List<Child> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, id)
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED)
        val cursor = resolver.query(children, columns, null as Bundle?, null) ?: throw FileNotFoundException(children.toString())
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val modified = if (it.isNull(3)) 0L else it.getLong(3)
                    add(Child(it.getString(0), it.getString(1), it.getString(2) == Document.MIME_TYPE_DIR, modified))
                }
            }
        }
    }
}
