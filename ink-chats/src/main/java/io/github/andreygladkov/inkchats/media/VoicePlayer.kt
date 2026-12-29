package io.github.andreygladkov.inkchats.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import java.io.IOException

/** [speed] is null while the message is not in the player at all. */
data class Playback(val isPlaying: Boolean, val speed: Float?) {
    val speedLabel: String get() = speed?.let { "${it.toString().removeSuffix(".0")}×" }.orEmpty()

    companion object {
        val STOPPED = Playback(false, null)
    }
}

/** Plays one voice message at a time. [onChange] names the message whose playback changed. */
class VoicePlayer(context: Context, private val onChange: (Long) -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change -> if (change < 0) pause() }
        .build()
    private var player: MediaPlayer? = null
    private var current = 0L
    private var isPlaying = false
    private var speed = 1f

    fun playbackOf(id: Long): Playback = if (id == current && player != null) Playback(isPlaying, speed) else Playback.STOPPED

    /** False when the file cannot be played. */
    fun toggle(id: Long, path: String): Boolean {
        if (id == current && player != null) {
            if (isPlaying) pause() else resume()
            return true
        }
        stop()
        val created = MediaPlayer()
        try {
            created.setAudioAttributes(attributes)
            created.setDataSource(path)
            created.prepare()
        } catch (_: IOException) {
            created.release()
            return false
        } catch (_: IllegalStateException) {
            created.release()
            return false
        }
        created.setOnCompletionListener { stop() }
        player = created
        current = id
        resume()
        return true
    }

    fun nextSpeed() {
        speed = SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]
        if (isPlaying) applySpeed()
        onChange(current)
    }

    fun stop() {
        val stopped = player ?: return
        player = null
        isPlaying = false
        stopped.release()
        audio.abandonAudioFocusRequest(focus)
        onChange(current)
    }

    private fun resume() {
        audio.requestAudioFocus(focus)
        player?.start()
        isPlaying = true
        applySpeed()
        onChange(current)
    }

    fun pause() {
        if (!isPlaying) return
        player?.pause()
        isPlaying = false
        audio.abandonAudioFocusRequest(focus)
        onChange(current)
    }

    /** Setting a speed on a paused player starts it, so it is set only while playing. */
    private fun applySpeed() {
        player?.playbackParams = PlaybackParams().allowDefaults().setSpeed(speed)
    }

    private companion object {
        val SPEEDS = listOf(1f, 1.5f, 2f)
    }
}
