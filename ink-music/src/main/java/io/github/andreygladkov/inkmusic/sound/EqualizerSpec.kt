package io.github.andreygladkov.inkmusic.sound

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.annotation.VisibleForTesting

/** What the phone's equalizer offers. Band frequencies are in hertz, levels in millibels. */
data class EqualizerSpec(val bandsHz: List<Int>, val levels: IntRange, val presets: List<Preset>, val hasBass: Boolean) {
    data class Preset(val name: String, val levels: List<Int>)

    fun levelsOf(sound: Sound): List<Int> =
        presets.getOrNull(sound.preset)?.levels ?: List(bandsHz.size) { sound.custom.getOrElse(it) { 0 }.coerceIn(levels) }

    companion object {
        @VisibleForTesting
        var read: (Context) -> EqualizerSpec? = ::readFromPhone
        private var cached: EqualizerSpec? = null

        /** A vendor effect may report no bands at all, which leaves nothing to show or to set. */
        fun of(context: Context): EqualizerSpec? = cached ?: read(context)?.takeIf { it.bandsHz.isNotEmpty() }.also { cached = it }

        @VisibleForTesting
        fun forget() {
            cached = null
        }

        /** Read from effects on a session of its own, so asking does not touch what plays. */
        private fun readFromPhone(context: Context): EqualizerSpec? {
            val session = context.getSystemService(AudioManager::class.java).generateAudioSessionId()
            val equalizer = runCatching { Equalizer(0, session) }.getOrNull() ?: return null
            return try {
                val bands = (0 until equalizer.numberOfBands).map { it.toShort() }
                val (min, max) = equalizer.bandLevelRange.map(Short::toInt)
                val presets = (0 until equalizer.numberOfPresets).map { it.toShort() }.map { preset ->
                    equalizer.usePreset(preset)
                    Preset(equalizer.getPresetName(preset), bands.map { equalizer.getBandLevel(it).toInt() })
                }
                EqualizerSpec(bands.map { equalizer.getCenterFreq(it) / MILLIHERTZ }, min..max, presets, hasBass(session))
            } catch (_: RuntimeException) {
                null
            } finally {
                equalizer.release()
            }
        }

        private fun hasBass(session: Int): Boolean {
            val bass = runCatching { BassBoost(0, session) }.getOrNull() ?: return false
            return try {
                bass.strengthSupported
            } catch (_: RuntimeException) {
                false
            } finally {
                bass.release()
            }
        }

        private const val MILLIHERTZ = 1000
    }
}
