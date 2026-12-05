package io.github.andreygladkov.inknotes.vault

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import io.github.andreygladkov.ink.files.DocumentTree
import java.io.FileNotFoundException
import java.io.IOException

class VaultTree(private val resolver: ContentResolver, val uri: Uri) {
    private val documents = DocumentTree(resolver, uri)

    val isGranted: Boolean get() = documents.isGranted

    val name: String? get() = documents.name

    /** Every file but a note is an attachment, since a note can link to a file of any kind. */
    fun listing(): Listing {
        val folders = mutableListOf<String>()
        val notes = mutableListOf<Note>()
        val attachments = mutableListOf<Attachment>()
        for (entry in documents.walk()) {
            val document = entry.document
            when {
                document.isDirectory -> folders += entry.path
                document.name.endsWith(Note.EXTENSION) -> notes += Note(entry.path, document.id, document.modified)
                else -> attachments += Attachment(entry.path, document.id)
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

    fun documentUri(documentId: String): Uri = documents.documentUri(documentId)
}
