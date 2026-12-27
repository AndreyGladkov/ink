package io.github.andreygladkov.inkchats.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
import java.io.IOException

class Recording(val path: String, val seconds: Int, val waveform: ByteArray)

class VoiceRecorder(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .build()
    private val folder = folder(context)
    private val loudness = mutableListOf<Int>()
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private val listen = object : Runnable {
        override fun run() {
            loudness += recorder?.maxAmplitude ?: return
            main.postDelayed(this, SAMPLE_MS)
        }
    }

    val isRecording: Boolean get() = recorder != null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        folder.mkdirs()
        audio.requestAudioFocus(focus)
        val target = File(folder, "${System.currentTimeMillis()}.ogg")
        @Suppress("DEPRECATION")
        val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        try {
            created.setAudioSource(MediaRecorder.AudioSource.MIC)
            created.setOutputFormat(MediaRecorder.OutputFormat.OGG)
            created.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
            created.setAudioChannels(1)
            created.setAudioSamplingRate(SAMPLE_RATE)
            created.setAudioEncodingBitRate(BIT_RATE)
            created.setOutputFile(target)
            created.prepare()
            created.start()
        } catch (_: IOException) {
            return failed(created, target)
        } catch (_: RuntimeException) {
            return failed(created, target)
        }
        recorder = created
        file = target
        startedAt = SystemClock.elapsedRealtime()
        loudness.clear()
        main.post(listen)
        return true
    }

    /** Null when nothing was recorded, such as when it is stopped at once. */
    fun stop(): Recording? {
        val stopped = recorder ?: return null
        val target = file ?: return null
        recorder = null
        main.removeCallbacks(listen)
        val seconds = ((SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()
        // MediaRecorder.stop() throws when no sound has reached the file yet.
        val isWritten = runCatching { stopped.stop() }.isSuccess
        stopped.release()
        audio.abandonAudioFocusRequest(focus)
        if (!isWritten || seconds < 1) {
            target.delete()
            return null
        }
        return Recording(target.path, seconds, Waveform.encode(loudness))
    }

    private fun failed(created: MediaRecorder, target: File): Boolean {
        created.release()
        audio.abandonAudioFocusRequest(focus)
        target.delete()
        return false
    }

    companion object {
        private const val SAMPLE_RATE = 48_000
        private const val BIT_RATE = 32_000
        private const val SAMPLE_MS = 100L

        fun folder(context: Context) = File(context.filesDir, "voice")

        /** Leaves alone a [path] that is not a recording of this app. */
        fun delete(context: Context, path: String) {
            // TDLib gives back the path with its symlinks resolved, and filesDir has one.
            val file = File(path).canonicalFile
            if (file.parentFile == folder(context).canonicalFile) file.delete()
        }
    }
}

object Waveform {
    private const val BARS = 100
    private const val BITS = 5
    private const val MAX = 31

    /** At most 100 bars of 5 bits each, packed one after another from the lowest bit, as Telegram's apps read them. */
    fun encode(loudness: List<Int>): ByteArray {
        val bars = if (loudness.size <= BARS) loudness else List(BARS) { bar ->
            loudness.subList(bar * loudness.size / BARS, (bar + 1) * loudness.size / BARS).max()
        }
        val loudest = (bars.maxOrNull() ?: 0).coerceAtLeast(1)
        val bytes = ByteArray((bars.size * BITS + 7) / 8)
        bars.forEachIndexed { index, value ->
            val level = value * MAX / loudest
            repeat(BITS) { bit ->
                val at = index * BITS + bit
                if (level shr bit and 1 == 1) bytes[at / 8] = (bytes[at / 8].toInt() or (1 shl at % 8)).toByte()
            }
        }
        return bytes
    }
}
