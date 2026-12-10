package io.github.andreygladkov.inkmusic.sound

import android.content.Context
import androidx.core.content.edit
import io.github.andreygladkov.ink.inkPrefs
import kotlin.math.roundToInt

/** Band levels are in millibels, as the platform equalizer takes them. */
data class Sound(val isOn: Boolean = false, val preset: Int = CUSTOM, val custom: List<Int> = emptyList(), val bass: Int = 0) {
    fun withLevel(shown: List<Int>, band: Int, level: Int, range: IntRange): Sound {
        val levels = shown.toMutableList()
        levels[band] = roundToStep(level).coerceIn(range)
        return copy(preset = CUSTOM, custom = levels)
    }

    companion object {
        const val CUSTOM = -1
        const val STEP_MB = 100
        val BASS_STEPS = 0..5
        private const val BASS_STRENGTH_PER_STEP = 200
        private const val PREFIX = "sound_"
        private const val PREF_ON = "${PREFIX}on"
        private const val PREF_PRESET = "${PREFIX}preset"
        private const val PREF_CUSTOM = "${PREFIX}custom"
        private const val PREF_BASS = "${PREFIX}bass"

        fun bassStrength(step: Int) = step.coerceIn(BASS_STEPS) * BASS_STRENGTH_PER_STEP

        fun of(context: Context): Sound {
            val prefs = context.inkPrefs()
            return Sound(
                isOn = prefs.getBoolean(PREF_ON, false),
                preset = prefs.getInt(PREF_PRESET, CUSTOM),
                custom = prefs.getString(PREF_CUSTOM, null).orEmpty().split(',').mapNotNull(String::toIntOrNull),
                bass = prefs.getInt(PREF_BASS, 0),
            )
        }

        fun save(context: Context, sound: Sound) = context.inkPrefs().edit {
            putBoolean(PREF_ON, sound.isOn)
            putInt(PREF_PRESET, sound.preset)
            putString(PREF_CUSTOM, sound.custom.joinToString(","))
            putInt(PREF_BASS, sound.bass)
        }

        fun isPref(key: String?) = key == null || key.startsWith(PREFIX)

        private fun roundToStep(level: Int) = (level.toFloat() / STEP_MB).roundToInt() * STEP_MB
    }
}
