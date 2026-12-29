package io.github.andreygladkov.inkbrowser.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.PowerManager

/** What sounds in the pages, and its place among the sounds of other apps: it gives way to a call and to another player. */
class Playback(private val context: Context) {
    interface Source {
        val title: String
        val site: String?
        fun play()
        fun pause()
    }

    var source: Source? = null
        private set
    var isPlaying = false
        private set

    /** Paused only for as long as a call or the like goes on. */
    var isInterrupted = false
        private set
    private var isPausedHere = false
    private val listeners = mutableListOf<() -> Unit>()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val wakeLock = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "InkBrowser:playback").apply { setReferenceCounted(false) }

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
        .setOnAudioFocusChangeListener(::onFocusChanged)
        .build()

    private val onHeadphonesGone = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = pause()
    }

    fun listen(listener: () -> Unit) {
        listeners += listener
    }

    fun stopListening(listener: () -> Unit) {
        listeners -= listener
    }

    /** [playing] is null when nothing sounds; [isGone] tells that what sounded last is no longer open. */
    fun follow(playing: Source?, isGone: (Source) -> Boolean) {
        source = playing ?: source?.takeUnless(isGone)
        val wasPlaying = isPlaying
        isPlaying = playing != null
        if (isPlaying && !wasPlaying) begin() else if (!isPlaying && wasPlaying) end()
        tell()
    }

    fun tell() = listeners.toList().forEach { it() }

    fun play() {
        source?.play()
    }

    fun pause() = pause(isInterruption = false)

    private fun pause(isInterruption: Boolean) {
        isInterrupted = isInterruption
        isPausedHere = true
        source?.pause()
    }

    private fun begin() {
        isInterrupted = false
        isPausedHere = false
        wakeLock.acquire(LONGEST_MS)
        context.registerReceiver(onHeadphonesGone, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_FAILED) pause()
    }

    private fun end() {
        wakeLock.release()
        if (!isPausedHere) wakeLock.acquire(UNTIL_NEXT_MS)
        context.unregisterReceiver(onHeadphonesGone)
        if (!isInterrupted) audio.abandonAudioFocusRequest(focus)
    }

    private fun onFocusChanged(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (isPlaying) pause(isInterruption = true)
            AudioManager.AUDIOFOCUS_GAIN -> if (isInterrupted) {
                isInterrupted = false
                play()
            }
        }
    }

    private companion object {
        /** Time for a page to load what comes next in its list before the phone may fall asleep. */
        const val UNTIL_NEXT_MS = 60 * 1000L
        const val LONGEST_MS = 6 * 60 * 60 * 1000L
    }
}
