package io.github.andreygladkov.ink.files

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import java.io.FileNotFoundException

/** A folder chosen in the system folder picker, read through its documents provider. */
class DocumentTree(private val resolver: ContentResolver, val uri: Uri) {
    class Document(val id: String, val name: String, val mimeType: String, val modified: Long, val size: Long) {
        val isDirectory: Boolean get() = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
    }

    val rootId: String get() = DocumentsContract.getTreeDocumentId(uri)

    val isGranted: Boolean get() = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }

    val name: String?
        get() = runCatching {
            resolver.query(documentUri(rootId), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null as Bundle?, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()

    class Entry(val path: String, val document: Document)

    /**
     * Every folder and file under the root, a folder before what is in it. Names that start with a dot are hidden
     * files on Android and in Obsidian (.obsidian, .trash, .thumbnails), so they and what they hold are left out.
     */
    fun walk(): List<Entry> {
        val found = mutableListOf<Entry>()
        val pending = ArrayDeque(listOf(rootId to ""))
        while (pending.isNotEmpty()) {
            val (id, path) = pending.removeFirst()
            // A sync can remove a subfolder between listing its parent and listing it; only the root must be readable.
            val listed = if (path.isEmpty()) children(id) else runCatching { children(id) }.getOrNull() ?: continue
            for (child in listed) {
                if (child.name.startsWith('.')) continue
                val childPath = if (path.isEmpty()) child.name else "$path/${child.name}"
                found += Entry(childPath, child)
                if (child.isDirectory) pending += child.id to childPath
            }
        }
        return found
    }

    fun documentUri(documentId: String): Uri = DocumentsContract.buildDocumentUriUsingTree(uri, documentId)

    fun children(documentId: String): List<Document> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, documentId)
        val cursor = resolver.query(children, COLUMNS, null as Bundle?, null) ?: throw FileNotFoundException(children.toString())
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val modified = if (it.isNull(3)) 0L else it.getLong(3)
                    val size = if (it.isNull(4)) 0L else it.getLong(4)
                    add(Document(it.getString(0), it.getString(1), it.getString(2).orEmpty(), modified, size))
                }
            }
        }
    }

    private companion object {
        val COLUMNS = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
    }
}
