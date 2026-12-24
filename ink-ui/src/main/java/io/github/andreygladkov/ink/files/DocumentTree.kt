package io.github.andreygladkov.ink.files

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import java.io.FileNotFoundException
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService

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
     * With [lister] the folders of one level are listed at once, each listing mostly waiting on the provider; the
     * entries come in the same order either way.
     */
    fun walk(lister: ExecutorService? = null): List<Entry> {
        val found = mutableListOf<Entry>()
        var level = listOf(rootId to "")
        while (level.isNotEmpty()) {
            val listings = if (lister == null) level.map { folder -> listing(folder) }
            else level.map { folder -> lister.submit<List<Entry>?> { listing(folder) } }.map { listed ->
                try {
                    listed.get()
                } catch (e: ExecutionException) {
                    throw e.cause ?: e
                }
            }
            val next = mutableListOf<Pair<String, String>>()
            listings.forEach { entries ->
                entries.orEmpty().forEach { entry ->
                    found += entry
                    if (entry.document.isDirectory) next += entry.document.id to entry.path
                }
            }
            level = next
        }
        return found
    }

    /** A sync can remove a subfolder between listing its parent and listing it; only the root must be readable. */
    private fun listing(folder: Pair<String, String>): List<Entry>? {
        val (id, path) = folder
        val listed = if (path.isEmpty()) children(id) else runCatching { children(id) }.getOrNull() ?: return null
        return listed.filterNot { it.name.startsWith('.') }.map { child ->
            Entry(if (path.isEmpty()) child.name else "$path/${child.name}", child)
        }
    }

    fun documentUri(documentId: String): Uri = DocumentsContract.buildDocumentUriUsingTree(uri, documentId)

    /** Null when the document cannot be read, 0 when its provider tells no date. */
    fun modified(documentId: String): Long? = runCatching {
        resolver.query(documentUri(documentId), arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED), null as Bundle?, null)
            ?.use { if (it.moveToFirst()) it.getLong(0) else null }
    }.getOrNull()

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
