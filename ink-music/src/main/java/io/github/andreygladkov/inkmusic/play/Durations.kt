package io.github.andreygladkov.inkmusic.play

import androidx.media3.common.C
import java.util.Locale

object Durations {
    fun format(ms: Long): String {
        if (ms == C.TIME_UNSET || ms < 0) return "–:––"
        val seconds = ms / 1000
        val hours = seconds / 3600
        val minutes = seconds / 60 % 60
        return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds % 60)
        else String.format(Locale.ROOT, "%d:%02d", minutes, seconds % 60)
    }

    fun position(positionMs: Long, durationMs: Long) = "${format(positionMs)} / ${format(durationMs)}"
}
