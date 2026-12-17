package io.github.andreygladkov.inklauncher.screentime

import android.content.Context
import io.github.andreygladkov.inklauncher.R

/** A chart's height in whole steps of a round length, so its grid lines read as plain minutes or hours. */
data class TimeScale(val stepMinutes: Int, val lines: Int) {
    val topMs: Long get() = stepMinutes * lines * ScreenTimeText.MINUTE_MS

    fun label(context: Context, line: Int): String {
        val minutes = stepMinutes * line
        return if (minutes % 60 == 0) context.getString(R.string.duration_hours, minutes / 60) else context.getString(R.string.duration_minutes, minutes)
    }

    companion object {
        private val STEPS = listOf(5, 10, 15, 20, 30, 60, 120, 180, 240, 360, 480, 720, 1440)
        private const val MAX_LINES = 4

        fun of(maxMs: Long): TimeScale {
            val minutes = (maxMs + ScreenTimeText.MINUTE_MS - 1) / ScreenTimeText.MINUTE_MS
            val step = STEPS.firstOrNull { (minutes + it - 1) / it <= MAX_LINES } ?: STEPS.last()
            return TimeScale(step, ((minutes + step - 1) / step).toInt().coerceAtLeast(1))
        }
    }
}
