package io.github.andreygladkov.inkmusic.sound

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer

/** Plays [Sound] on the player's audio session; null plays it unchanged. */
interface SoundOutput {
    fun attach(sessionId: Int)

    fun play(sound: Sound?)

    fun release()
}

/**
 * An audio effect throws once another app with a higher priority takes control of it or the effect engine goes
 * away, so every call is allowed to fail and the music plays on unchanged.
 */
class AudioFxOutput : SoundOutput {
    private var equalizer: Equalizer? = null
    private var bass: BassBoost? = null

    override fun attach(sessionId: Int) {
        release()
        equalizer = runCatching { Equalizer(0, sessionId) }.getOrNull()
        bass = runCatching { BassBoost(0, sessionId) }.getOrNull()
    }

    override fun play(sound: Sound?) {
        equalizer?.tryTo {
            if (sound != null) tune(sound)
            enabled = sound != null
        }
        bass?.tryTo {
            val strength = sound?.let { Sound.bassStrength(it.bass) } ?: 0
            if (strength > 0 && strengthSupported) setStrength(strength.toShort())
            enabled = strength > 0
        }
    }

    override fun release() {
        equalizer?.tryTo { release() }
        bass?.tryTo { release() }
        equalizer = null
        bass = null
    }

    private fun Equalizer.tune(sound: Sound) {
        if (sound.preset in 0 until numberOfPresets) return usePreset(sound.preset.toShort())
        val (min, max) = bandLevelRange.map(Short::toInt)
        repeat(numberOfBands.toInt()) { band -> setBandLevel(band.toShort(), sound.custom.getOrElse(band) { 0 }.coerceIn(min, max).toShort()) }
    }

    private fun <T : AudioEffect> T.tryTo(action: T.() -> Unit) {
        try {
            action()
        } catch (_: RuntimeException) {
        }
    }
}
