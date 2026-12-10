package io.github.andreygladkov.inkmusic.sound

import android.content.Context
import io.github.andreygladkov.inkmusic.R
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.roundToInt

object SoundLabels {
    private const val HERTZ_IN_KILOHERTZ = 1000
    private const val MINUS = '−'

    /**
     * The names the AOSP equalizer bundle gives its presets, compared by their letters alone: a vendor build of the
     * bundle may spell them otherwise. A phone with other presets shows their own names.
     */
    private val PRESETS = mapOf(
        "normal" to R.string.preset_normal,
        "classical" to R.string.preset_classical,
        "dance" to R.string.preset_dance,
        "flat" to R.string.preset_flat,
        "folk" to R.string.preset_folk,
        "heavymetal" to R.string.preset_heavy_metal,
        "hiphop" to R.string.preset_hip_hop,
        "jazz" to R.string.preset_jazz,
        "pop" to R.string.preset_pop,
        "rock" to R.string.preset_rock,
    )

    fun preset(context: Context, name: String): String = PRESETS[name.filter(Char::isLetter).lowercase()]?.let(context::getString) ?: name.trim()

    fun frequency(context: Context, hz: Int): String {
        if (hz < HERTZ_IN_KILOHERTZ) return context.getString(R.string.hertz, hz.toString())
        val kilohertz = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(hz.toDouble() / HERTZ_IN_KILOHERTZ)
        return context.getString(R.string.kilohertz, kilohertz)
    }

    fun level(context: Context, millibels: Int): String {
        val decibels = (millibels.toFloat() / Sound.STEP_MB).roundToInt()
        val number = when {
            decibels > 0 -> "+$decibels"
            decibels < 0 -> "$MINUS${abs(decibels)}"
            else -> "0"
        }
        return context.getString(R.string.decibels, number)
    }
}
