package io.github.andreygladkov.inkchats.media

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/** Hands downloaded files over to other apps and to the phone's Downloads. */
object SavedFiles {
    private const val UNKNOWN_TYPE = "application/octet-stream"
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** False when no app on the phone opens such files. */
    fun open(context: Context, path: String, mimeType: String): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(path))
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, typeOf(path, mimeType)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(null, uri)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun save(context: Context, path: String, mimeType: String, onSaved: (Boolean) -> Unit) {
        val app = context.applicationContext
        executor.execute {
            val isSaved = copy(app, File(path), typeOf(path, mimeType))
            main.post { onSaved(isSaved) }
        }
    }

    private fun copy(context: Context, file: File, type: String): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, type)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        var target: Uri? = null
        return runCatching {
            target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException()
            resolver.openOutputStream(target)?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: throw IOException()
            resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }.onFailure { target?.let { resolver.delete(it, null, null) } }.isSuccess
    }

    fun typeOf(path: String, mimeType: String): String = mimeType.takeUnless { it.isEmpty() || it == UNKNOWN_TYPE }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(File(path).extension.lowercase())
        ?: UNKNOWN_TYPE
}
