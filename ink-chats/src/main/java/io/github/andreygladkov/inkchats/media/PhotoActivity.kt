package io.github.andreygladkov.inkchats.media

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkchats.LookActivity
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi

class PhotoActivity : LookActivity() {
    private val chatId by lazy { intent.getLongExtra(EXTRA_CHAT, 0) }
    private val messageId by lazy { intent.getLongExtra(EXTRA_MESSAGE, 0) }
    private var shown: Media.Photo? = null
    private var canSave = false
    private var isOpened = false
    private var state = FileState.ABSENT
    private lateinit var photo: ZoomView
    private lateinit var note: InkTextView
    private lateinit var save: InkButton
    private var path = ""
    private val observer: (TdApi.Object) -> Unit = { update -> if (update is TdApi.UpdateFile && update.file.id == shown?.fullId) show(update.file) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        photo = ZoomView(this).apply {
            contentDescription = getString(R.string.photo)
            onFailed = { say(R.string.photo_failed) }
            onShown = ::tellOpened
        }
        note = InkTextView(this).apply {
            gravity = Gravity.CENTER
            setText(R.string.chats_loading)
        }
        save = InkHeader.button(this, R.drawable.ic_download, getString(R.string.file_save), ::save).apply { isInvisible = true }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(FrameLayout(this@PhotoActivity).apply {
                addView(photo)
                addView(note, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(LinearLayout(this@PhotoActivity).apply {
                addView(InkHeader.back(this@PhotoActivity, ::finish))
                addView(View(this@PhotoActivity), LinearLayout.LayoutParams(0, 0, 1f))
                addView(save)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        session.observe(observer)
        session.whenReady { if (!isDestroyed) load() }
    }

    /** The message is asked for anew: TDLib numbers its files afresh each time it starts. */
    private fun load() {
        val remoteId = intent.getStringExtra(EXTRA_REMOTE_FILE) ?: return loadMessage()
        session.send(TdApi.GetRemoteFile(remoteId, null)) { result ->
            if (isDestroyed) return@send
            if (result !is TdApi.File) return@send say(R.string.photo_failed)
            download(Media.Photo(FileRef.of(result, session.chats::file), result.id, intent.getIntExtra(EXTRA_WIDTH, 0), intent.getIntExtra(EXTRA_HEIGHT, 0)))
        }
    }

    private fun loadMessage() = session.send(TdApi.GetMessage(chatId, messageId)) { result ->
        if (isDestroyed) return@send
        val found = (result as? TdApi.Message)?.let { Media.of(it.content, session.chats::file) } as? Media.Photo ?: return@send say(R.string.photo_failed)
        canSave = result.canBeSaved
        if (found.isSecret) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        download(found)
    }

    /** This starts the timer that destroys a secret photo, so it waits until the photo is seen. */
    private fun tellOpened() {
        if (isOpened || shown?.isSecret != true) return
        isOpened = true
        session.send(TdApi.OpenMessageContent(chatId, messageId))
    }

    private fun download(found: Media.Photo) {
        shown = found
        session.send(TdApi.DownloadFile(found.fullId, PRIORITY, 0, 0, false)) { file ->
            if (isDestroyed) return@send
            if (file is TdApi.File) show(file) else if (file is TdApi.Error) say(R.string.photo_failed)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        session.stopObserving(observer)
    }

    private fun show(file: TdApi.File) {
        val photoShown = shown ?: return
        val before = state
        state = FileState.of(file)
        if (before == FileState.LOADING && state == FileState.ABSENT) return say(R.string.photo_failed)
        if (path.isNotEmpty() || state != FileState.READY) return
        path = file.local.path
        note.isVisible = false
        save.isInvisible = !canSave
        photo.show(path, photoShown.width, photoShown.height)
    }

    private fun save() {
        save.isEnabled = false
        SavedFiles.save(this, path, "image/jpeg") { isSaved ->
            save.isEnabled = !isSaved
            say(if (isSaved) R.string.file_saved else R.string.file_not_saved)
        }
    }

    private fun say(text: Int) {
        note.setText(text)
        note.setBackgroundColor(InkStyle.of(this).background)
        note.isVisible = true
        note.removeCallbacks(hideNote)
        if (path.isNotEmpty()) note.postDelayed(hideNote, NOTE_MS)
    }

    private val hideNote = Runnable { note.isVisible = false }

    companion object {
        private const val EXTRA_CHAT = "chat"
        private const val EXTRA_MESSAGE = "message"
        private const val EXTRA_REMOTE_FILE = "remote_file"
        private const val EXTRA_WIDTH = "width"
        private const val EXTRA_HEIGHT = "height"
        private const val PRIORITY = 32
        private const val NOTE_MS = 2000L

        fun intent(context: Context, chatId: Long, messageId: Long): Intent = Intent(context, PhotoActivity::class.java)
            .putExtra(EXTRA_CHAT, chatId)
            .putExtra(EXTRA_MESSAGE, messageId)

        /** For a picture that belongs to no message of a chat. */
        fun intent(context: Context, remoteFileId: String, width: Int, height: Int): Intent = Intent(context, PhotoActivity::class.java)
            .putExtra(EXTRA_REMOTE_FILE, remoteFileId)
            .putExtra(EXTRA_WIDTH, width)
            .putExtra(EXTRA_HEIGHT, height)
    }
}
