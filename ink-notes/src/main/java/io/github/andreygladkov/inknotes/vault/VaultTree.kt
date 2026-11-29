package io.github.andreygladkov.inknotes.vault

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.FileNotFoundException
import java.io.IOException

class VaultTree(private val resolver: ContentResolver, val uri: Uri) {
    private class Child(val id: String, val name: String, val isDirectory: Boolean, val modified: Long)

    private val rootId get() = DocumentsContract.getTreeDocumentId(uri)

    val isGranted: Boolean get() = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }

    /**
     * Folders and files whose names start with a dot, like .obsidian and .trash, are left out as Obsidian does.
     * Every other file is an attachment, since a note can link to a file of any kind.
     */
    fun listing(): Listing {
        val folders = mutableListOf<String>()
        val notes = mutableListOf<Note>()
        val attachments = mutableListOf<Attachment>()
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
                } else {
                    attachments += Attachment(childPath, child.id)
                }
            }
        }
        return Listing(name.orEmpty(), folders, notes, attachments)
    }

    fun read(documentId: String): String? = readBytes(documentId)?.toString(Charsets.UTF_8)

    fun readBytes(documentId: String): ByteArray? = runCatching {
        resolver.openInputStream(documentUri(documentId))?.use { it.readBytes() }
    }.getOrNull()

    /**
     * Documents providers have no atomic replace: the file is emptied before the new text goes in. So the text is
     * read back, and the previous bytes are put back when the write failed or the file holds something else.
     */
    fun replace(documentId: String, previous: ByteArray, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        try {
            overwrite(documentId, bytes)
            if (readBytes(documentId)?.contentEquals(bytes) != true) throw IOException("$documentId was not written in full")
        } catch (failure: Exception) {
            runCatching { overwrite(documentId, previous) }
            throw failure
        }
    }

    private fun overwrite(documentId: String, bytes: ByteArray) {
        val stream = resolver.openOutputStream(documentUri(documentId), TRUNCATE) ?: throw FileNotFoundException(documentId)
        stream.use { it.write(bytes) }
    }

    fun decode(documentId: String, maxWidth: Int, maxHeight: Int = Int.MAX_VALUE): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(documentUri(documentId))?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth || bounds.outHeight / (sample * 2) >= maxHeight) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        resolver.openInputStream(documentUri(documentId))?.use { BitmapFactory.decodeStream(it, null, options) }
    }.getOrNull()

    private companion object {
        /** "w" alone leaves the old tail of a longer file in place on some providers. */
        const val TRUNCATE = "wt"
    }

    fun documentUri(documentId: String): Uri = DocumentsContract.buildDocumentUriUsingTree(uri, documentId)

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
