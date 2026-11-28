package io.github.andreygladkov.inknotes.browse

import android.content.Context
import io.github.andreygladkov.ink.ui.DatePatterns
import io.github.andreygladkov.inknotes.R
import java.time.Instant
import java.time.ZonedDateTime

object ModifiedLabel {
    fun of(context: Context, modifiedMillis: Long, now: ZonedDateTime = ZonedDateTime.now()): String {
        val locale = context.resources.configuration.locales[0]
        val modified = Instant.ofEpochMilli(modifiedMillis).atZone(now.zone)
        val day = modified.toLocalDate()
        val today = now.toLocalDate()
        return when {
            day == today -> DatePatterns.time(context, locale).format(modified)
            day == today.minusDays(1) -> context.getString(R.string.yesterday)
            day.year == today.year -> DatePatterns.formatter(locale, "dMMM").format(modified)
            else -> DatePatterns.formatter(locale, "dMMMy").format(modified)
        }
    }
}
