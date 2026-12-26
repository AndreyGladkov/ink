package io.github.andreygladkov.inkbrowser.downloads

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import io.github.andreygladkov.inkbrowser.R
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Executors

/** Files being saved to the phone's Downloads, and those saved there before, which the phone itself keeps the list of. */
class Downloads(private val context: Context) {
    class Running(val id: Int, val offer: FileOffer, internal val body: InputStream) {
        @Volatile internal var isCancelled = false

        /** Null while the size is not known. */
        var percent: Int? = offer.size?.let { 0 }
            internal set
    }

    class Saved(val uri: Uri, val name: String, val type: String, val size: Long)

    private val saving = Executors.newFixedThreadPool(AT_ONCE)
    private val main = Handler(Looper.getMainLooper())
    private val current = mutableListOf<Running>()
    private val listeners = mutableSetOf<() -> Unit>()
    private var lastId = 0

    val running: List<Running> get() = current

    fun listen(listener: () -> Unit) {
        listeners += listener
    }

    fun stopListening(listener: () -> Unit) {
        listeners -= listener
    }

    fun start(offer: FileOffer, body: InputStream) {
        val download = Running(++lastId, offer, body)
        current += download
        DownloadService.start(context)
        changed()
        saving.execute {
            val saved = if (download.isCancelled) null else save(download)
            main.post { finish(download, saved) }
        }
    }

    fun cancel(download: Running) {
        download.isCancelled = true
        // Closing waits for a read in progress, which may be a long one on a slow network.
        Thread { runCatching { download.body.close() } }.start()
        current -= download
        changed()
    }

    fun cancelAll() = current.toList().forEach(::cancel)

    fun saved(): List<Saved> {
        val columns = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.SIZE)
        return context.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, columns, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { rows ->
            buildList {
                while (rows.moveToNext()) add(Saved(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, rows.getLong(0)),
                    rows.getString(1).orEmpty(), rows.getString(2).orEmpty(), rows.getLong(3)))
            }
        }.orEmpty()
    }

    fun open(uri: Uri, type: String) {
        try {
            context.startActivity(viewing(uri, type))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.prompt_no_app, Toast.LENGTH_LONG).show()
        }
    }

    private fun finish(download: Running, saved: Uri?) {
        if (download.isCancelled) return
        current -= download
        val name = download.offer.name
        if (saved != null) DownloadService.tellSaved(context, download, viewing(saved, download.offer.type))
        Toast.makeText(context, context.getString(if (saved != null) R.string.download_done else R.string.download_failed, name), Toast.LENGTH_LONG).show()
        changed()
    }

    private fun save(download: Running): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, download.offer.name)
            put(MediaStore.MediaColumns.MIME_TYPE, download.offer.type)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        var target: Uri? = null
        return runCatching {
            val file = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("No place for the file")
            target = file
            val received = resolver.openOutputStream(file)?.use { output -> download.body.use { copy(download, it, output::write) } } ?: throw IOException("The file is closed to writing")
            val size = download.offer.size
            if (download.isCancelled || size != null && received < size) throw IOException("The file is not whole")
            resolver.update(file, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            file
        }.onFailure { target?.let { resolver.delete(it, null, null) } }.getOrNull()
    }

    private fun copy(download: Running, body: InputStream, write: (ByteArray, Int, Int) -> Unit): Long {
        val buffer = ByteArray(BUFFER)
        val size = download.offer.size
        var received = 0L
        var told = 0
        while (!download.isCancelled) {
            val read = body.read(buffer)
            if (read < 0) break
            write(buffer, 0, read)
            received += read
            val percent = size?.let { (received * 100 / it).toInt().coerceAtMost(100) } ?: continue
            if (percent - told < STEP_PERCENT) continue
            told = percent
            main.post {
                download.percent = percent
                changed()
            }
        }
        return received
    }

    private fun changed() = listeners.toList().forEach { it() }

    private fun viewing(uri: Uri, type: String) = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    private companion object {
        const val AT_ONCE = 2
        const val BUFFER = 64 * 1024

        /** Each step told is a redraw of the panel. */
        const val STEP_PERCENT = 10
    }
}
