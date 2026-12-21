package io.github.andreygladkov.inkclock.stopwatch

object StopwatchLabels {
    /** From an hour on the hundredths are left out, so the big running time still fits one line on a small screen. */
    fun elapsed(ms: Long, hundredths: Boolean): String {
        val totalSeconds = ms / 1000
        val hours = totalSeconds / 3600
        val base = if (hours > 0) "%d:%02d:%02d".format(hours, totalSeconds / 60 % 60, totalSeconds % 60)
        else "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
        return if (hundredths && hours == 0L) "$base.%02d".format(ms % 1000 / 10) else base
    }
}
