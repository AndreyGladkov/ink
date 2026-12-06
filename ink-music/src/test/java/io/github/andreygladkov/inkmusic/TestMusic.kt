package io.github.andreygladkov.inkmusic

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.Tags
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.io.FileNotFoundException

class TestDocumentsProvider : DocumentsProvider() {
    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(arrayOf(DocumentsContract.Root.COLUMN_ROOT_ID))

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        cursor(projection).apply { add(this, documentId) }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val dir = file(parentDocumentId)
        if (!dir.isDirectory) throw FileNotFoundException(parentDocumentId)
        return cursor(projection).apply { dir.listFiles().orEmpty().forEach { add(this, "$parentDocumentId/${it.name}") } }
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(documentId), ParcelFileDescriptor.parseMode(mode))

    override fun isChildDocument(parentDocumentId: String, documentId: String) = documentId.startsWith("$parentDocumentId/")

    private fun cursor(projection: Array<out String>?) = MatrixCursor(projection ?: COLUMNS)

    private fun add(cursor: MatrixCursor, id: String) {
        val file = file(id)
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, id)
            add(Document.COLUMN_DISPLAY_NAME, file.name)
            add(Document.COLUMN_MIME_TYPE, if (file.isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream")
            add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            add(Document.COLUMN_SIZE, file.length())
        }
    }

    private fun file(id: String) = File(base, id)

    companion object {
        const val AUTHORITY = "io.github.andreygladkov.inkmusic.test.documents"
        private val COLUMNS = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE)
        lateinit var base: File

        fun register() {
            Robolectric.buildContentProvider(TestDocumentsProvider::class.java).create(ProviderInfo().apply {
                authority = AUTHORITY
                exported = true
                grantUriPermissions = true
                readPermission = Manifest.permission.MANAGE_DOCUMENTS
                writePermission = Manifest.permission.MANAGE_DOCUMENTS
            })
        }
    }
}

/** A music folder on disk, served as a tree from the system folder picker. */
class TestMusic(dir: File, name: String = "Music") {
    val root = File(dir, name).apply { mkdirs() }
    private val documentRoot = "${dir.name}/$name"
    val tree: Uri = DocumentsContract.buildTreeDocumentUri(TestDocumentsProvider.AUTHORITY, documentRoot)

    init {
        TestDocumentsProvider.base = dir.parentFile!!
        TestDocumentsProvider.register()
    }

    fun write(path: String, text: String = "audio") = File(root, path).apply {
        parentFile!!.mkdirs()
        writeText(text)
    }

    fun choose(context: Context, kind: MusicFolder.Kind = MusicFolder.Kind.MUSIC) = MusicFolder(context, kind).choose(tree)

    fun treeOf(context: Context) = DocumentTree(context.contentResolver, tree)

    fun pickResult(): Intent = Intent().setData(tree)

    /** What the media framework reads from [path]'s tags; untagged files read as having none. */
    fun tag(context: Context, path: String, tags: Tags) {
        val source = DataSource.toDataSource(context, treeOf(context).documentUri("$documentRoot/$path"))
        listOf(
            MediaMetadataRetriever.METADATA_KEY_TITLE to tags.title,
            MediaMetadataRetriever.METADATA_KEY_ARTIST to tags.artist,
            MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST to tags.albumArtist,
            MediaMetadataRetriever.METADATA_KEY_ALBUM to tags.album,
            MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER to tags.trackNumber?.toString(),
            MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER to tags.discNumber?.toString(),
            MediaMetadataRetriever.METADATA_KEY_DURATION to tags.durationMs?.toString(),
        ).forEach { (key, value) -> value?.let { ShadowMediaMetadataRetriever.addMetadata(source, key, it) } }
    }
}
