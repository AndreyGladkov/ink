package io.github.andreygladkov.inklauncher.screentime

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.inklauncher.R

/** The columns screen time is drawn in, in the order they stand side by side. */
enum class TimeKind(@param:StringRes val label: Int) {
    DRIFTING(R.string.drifting),
    ON_PURPOSE(R.string.on_purpose),
    UNCOUNTED(R.string.uncounted),
    TOTAL(R.string.total);

    fun of(day: DayUsage): Long = when (this) {
        DRIFTING -> day.drifting
        ON_PURPOSE -> day.onPurpose
        UNCOUNTED -> day.uncounted
        TOTAL -> day.total
    }

    companion object {
        private const val PREF_HIDDEN = "screen_time_hidden_kinds"

        fun shown(context: Context): List<TimeKind> {
            val hidden = context.inkPrefs().getStringSet(PREF_HIDDEN, emptySet()).orEmpty()
            return entries.filter { it.name !in hidden }
        }

        /** The last kind shown stays, so there is always something to draw. */
        fun setShown(context: Context, kind: TimeKind, shown: Boolean): Boolean {
            val now = shown(context)
            val next = if (shown) now + kind else now - kind
            if (next.isEmpty() || next.toSet() == now.toSet()) return false
            context.inkPrefs().edit { putStringSet(PREF_HIDDEN, (entries - next.toSet()).map { it.name }.toSet()) }
            return true
        }
    }
}
