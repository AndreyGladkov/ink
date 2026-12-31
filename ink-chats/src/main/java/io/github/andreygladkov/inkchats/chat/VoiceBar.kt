package io.github.andreygladkov.inkchats.chat

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.media.Recording
import io.github.andreygladkov.inkchats.media.UnsentVoices
import io.github.andreygladkov.inkchats.media.VoiceRecorder
import io.github.andreygladkov.inkchats.media.lengthLabel
import java.io.File
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

/**
 * Takes the place of the field while a voice message is recorded and until it is sent or thrown away. A recording left
 * unsent waits in [unsent] under its chat, so it is still there when the chat is opened again.
 */
class VoiceBar(context: Context, private val unsent: UnsentVoices, private val chatId: Long, private val onSend: (Recording) -> Unit, private val onClose: () -> Unit) : LinearLayout(context) {
    private val recorder = VoiceRecorder(context)
    private val status = InkTextView(context).apply { gravity = Gravity.CENTER }
    private val recording: Recording? get() = unsent.next(chatId)

    init {
        isVisible = false
        gravity = Gravity.CENTER_VERTICAL
        val gap = (GAP_DP * resources.displayMetrics.density).roundToInt()
        setPadding(gap, gap, gap, gap)
        addView(iconButton(context, InkR.drawable.ic_close, context.getString(R.string.voice_discard)).apply { setOnClickListener { discard() } })
        addView(status, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(iconButton(context, R.drawable.ic_send, context.getString(R.string.send)).apply { setOnClickListener { send() } })
    }

    val isRecording: Boolean get() = recorder.isRecording

    /** False when the microphone cannot be used now. */
    fun start(): Boolean {
        if (!recorder.start()) return false
        status.setText(R.string.voice_recording)
        isVisible = true
        keepScreenOn = true
        return true
    }

    /** Android gives no sound to an app that is not on the screen, so leaving ends the recording and keeps it unsent. */
    fun hold() {
        if (!recorder.isRecording) return
        keepScreenOn = false
        val held = recorder.stop() ?: return close()
        unsent.add(chatId, held)
        showUnsent()
    }

    fun showUnsent() {
        if (recorder.isRecording) return
        val held = recording ?: return if (isVisible) close() else Unit
        status.text = context.getString(R.string.voice_recorded, lengthLabel(held.seconds))
        isVisible = true
    }

    fun discard() {
        take()?.let { File(it.path).delete() }
        showNext()
    }

    fun discardAll() {
        do discard() while (recording != null)
    }

    private fun send() {
        val finished = take()
        showNext()
        finished?.let(onSend)
    }

    /** What is being recorded now comes before a message that was refused meanwhile. */
    private fun take(): Recording? = if (recorder.isRecording) recorder.stop() else unsent.take(chatId)

    private fun showNext() {
        keepScreenOn = false
        if (recording != null) showUnsent() else close()
    }

    private fun close() {
        isVisible = false
        keepScreenOn = false
        onClose()
    }

    private companion object {
        const val GAP_DP = 8f
    }
}
