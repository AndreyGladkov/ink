package io.github.andreygladkov.inknotes.vault

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import org.robolectric.Robolectric
import java.io.File
import java.io.FileNotFoundException

class TestDocumentsProvider : DocumentsProvider() {
    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(arrayOf(DocumentsContract.Root.COLUMN_ROOT_ID))

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        cursor(projection).apply { add(this, documentId) }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val dir = file(parentDocumentId)
        if (!dir.isDirectory || parentDocumentId in unlistable) throw FileNotFoundException(parentDocumentId)
        return cursor(projection).apply { dir.listFiles().orEmpty().forEach { add(this, "$parentDocumentId/${it.name}") } }
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val parsed = ParcelFileDescriptor.parseMode(mode)
        if (failingWrites > 0 && parsed and ParcelFileDescriptor.MODE_WRITE_ONLY != 0) {
            failingWrites--
            file(documentId).writeText("")
            return ParcelFileDescriptor.open(file(documentId), ParcelFileDescriptor.MODE_READ_ONLY)
        }
        return ParcelFileDescriptor.open(file(documentId), parsed)
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String) = documentId.startsWith("$parentDocumentId/")

    private fun cursor(projection: Array<out String>?) = MatrixCursor(projection ?: COLUMNS)

    private fun add(cursor: MatrixCursor, id: String) {
        val file = file(id)
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, id)
            add(Document.COLUMN_DISPLAY_NAME, file.name)
            add(Document.COLUMN_MIME_TYPE, if (file.isDirectory) Document.MIME_TYPE_DIR else "text/markdown")
            add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
        }
    }

    private fun file(id: String) = File(base, id)

    companion object {
        const val AUTHORITY = "io.github.andreygladkov.inknotes.test.documents"
        private val COLUMNS = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED)
        lateinit var base: File
        var unlistable: Set<String> = emptySet()
        var failingWrites = 0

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

class TestVault(dir: File, name: String = "Vault") {
    val root = File(dir, name).apply { mkdirs() }
    private val rootId = "${dir.name}/$name"
    val tree: Uri = DocumentsContract.buildTreeDocumentUri(TestDocumentsProvider.AUTHORITY, rootId)

    init {
        TestDocumentsProvider.base = dir.parentFile!!
        TestDocumentsProvider.unlistable = emptySet()
        TestDocumentsProvider.failingWrites = 0
        TestDocumentsProvider.register()
    }

    fun makeUnlistable(path: String) {
        TestDocumentsProvider.unlistable += if (path.isEmpty()) rootId else "$rootId/$path"
    }

    fun write(path: String, text: String = "", modified: Long? = null) = File(root, path).apply {
        parentFile!!.mkdirs()
        writeText(text)
        modified?.let(::setLastModified)
    }

    fun failNextWrite() {
        TestDocumentsProvider.failingWrites = 1
    }

    fun folder(path: String) = File(root, path).apply { mkdirs() }

    fun choose(context: Context) = Vault(context).choose(tree)

    fun treeOf(context: Context) = VaultTree(context.contentResolver, tree)

    fun pickResult(): Intent = Intent().setData(tree)
}
