package io.github.andreygladkov.inkmusic.sound

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.inkmusic.play.Queue

/** The equalizer is for music: a book always plays unchanged. */
class SoundWatch(private val context: Context, private val player: Player, private val output: SoundOutput) {
    private var played: Sound? = null
    private var hasPlayed = false
    private val onPrefs = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (Sound.isPref(key)) update() }
    private val onPlayer = object : Player.Listener {
        @OptIn(UnstableApi::class)
        override fun onAudioSessionIdChanged(audioSessionId: Int) = attach(audioSessionId)

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = update()
    }

    fun start(sessionId: Int) {
        context.inkPrefs().registerOnSharedPreferenceChangeListener(onPrefs)
        player.addListener(onPlayer)
        attach(sessionId)
    }

    fun stop() {
        context.inkPrefs().unregisterOnSharedPreferenceChangeListener(onPrefs)
        player.removeListener(onPlayer)
        output.release()
    }

    private fun attach(sessionId: Int) {
        output.attach(sessionId)
        hasPlayed = false
        update()
    }

    private fun update() {
        val wanted = Sound.of(context).takeIf { it.isOn && !Queue.isBook(player) }
        if (hasPlayed && wanted == played) return
        output.play(wanted)
        played = wanted
        hasPlayed = true
    }
}
