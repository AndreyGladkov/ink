package io.github.andreygladkov.inkbrowser.prompts

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.FileProvider
import io.github.andreygladkov.inkbrowser.R
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors

/** Asks other apps for the files a page wants. The engine reads files by their path only, so each is copied into the app first. */
class FileRequest(private val context: Context) {
    private val copying = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val folder = File(context.cacheDir, "uploads")
    private var question: Question.Files? = null
    private var photo: File? = null

    init {
        copying.execute { folder.deleteRecursively() }
    }

    fun choose(activity: Activity, asked: Question.Files) {
        val intent = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(asked.types.singleOrNull() ?: "*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, asked.types.toTypedArray())
        if (asked.isMultiple) intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        launch(activity, asked, intent, null)
    }

    fun takePhoto(activity: Activity, asked: Question.Files) = copying.execute {
        val file = File(newFolder(), "photo.jpg")
        main.post {
            val output = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, output)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            launch(activity, asked, intent, file)
        }
    }

    private fun launch(activity: Activity, asked: Question.Files, intent: Intent, output: File?) {
        question = asked
        photo = output
        try {
            @Suppress("DEPRECATION")
            activity.startActivityForResult(intent, REQUEST)
        } catch (_: ActivityNotFoundException) {
            giveUp(asked, R.string.prompt_no_app)
        }
    }

    fun onResult(resultCode: Int, data: Intent?) {
        val asked = question ?: return
        val taken = photo
        question = null
        photo = null
        if (resultCode != Activity.RESULT_OK) return asked.onCancel()
        if (taken != null) return asked.onChosen(listOf(taken))
        val clip = data?.clipData
        val given = if (clip != null) (0 until clip.itemCount).map { clip.getItemAt(it).uri } else listOfNotNull(data?.data)
        val chosen = if (asked.isMultiple) given else given.take(1)
        if (chosen.isEmpty()) return asked.onCancel()
        copying.execute {
            val files = try {
                chosen.map(::copy)
            } catch (_: IOException) {
                null
            } catch (_: RuntimeException) {
                null
            }
            main.post { if (files != null) asked.onChosen(files) else giveUp(asked, R.string.prompt_file_failed) }
        }
    }

    private fun giveUp(asked: Question.Files, reason: Int) {
        Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
        asked.onCancel()
    }

    private fun copy(uri: Uri): File {
        if (uri.scheme != "content") throw IOException("Not a shared file")
        val file = File(newFolder(), AcceptedFiles.fileName(nameOf(uri)))
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing to read")
        input.use { from -> file.outputStream().use(from::copyTo) }
        return file
    }

    private fun nameOf(uri: Uri): String? = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }

    private fun newFolder() = File(folder, UUID.randomUUID().toString()).apply { mkdirs() }

    companion object {
        const val REQUEST = 1
    }
}
