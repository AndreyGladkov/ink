package io.github.andreygladkov.inkcalendar.events

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import androidx.core.content.edit
import io.github.andreygladkov.ink.inkPrefs
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

class EventWriter(private val resolver: ContentResolver, private val zone: ZoneId) {
    /** Returns the new event's id, or null if the provider refused it. */
    fun insert(draft: EventDraft): Long? {
        val uri = resolver.insert(Events.CONTENT_URI, values(draft)) ?: return null
        val eventId = ContentUris.parseId(uri)
        draft.reminder?.let { addReminder(eventId, it) }
        return eventId
    }

    /**
     * [opened] is the occurrence as the form showed it. A series keeps its first day and moves by as much as that
     * occurrence was moved. A series that repeats otherwise or stops repeating starts where that occurrence is, the
     * day the person chose it on.
     */
    fun update(eventId: Long, draft: EventDraft, opened: EventDraft, reminderChanged: Boolean) {
        val keepsRepeating = opened.rule != null && draft.rule == opened.rule
        resolver.update(event(eventId), values(if (keepsRepeating) movedSeries(eventId, draft, opened) else draft), null, null)
        if (opened.rule != null && (draft.start != opened.start || draft.allDay != opened.allDay || !keepsRepeating)) dropExceptions(eventId)
        if (reminderChanged) replaceReminders(eventId, draft.reminder)
    }

    /** Returns the id of the event that now stands in for the occurrence at [begin], or null if the provider refused it. */
    fun updateOccurrence(eventId: Long, begin: Long, draft: EventDraft, reminderChanged: Boolean): Long? {
        val values = span(draft).apply {
            put(Events.ORIGINAL_INSTANCE_TIME, begin)
            put(Events.TITLE, draft.title)
            put(Events.HAS_ALARM, if (draft.reminder != null) 1 else 0)
        }
        val exception = resolver.insert(exception(eventId), values)?.let(ContentUris::parseId) ?: return null
        if (reminderChanged) replaceReminders(exception, draft.reminder) else copyReminders(eventId, exception)
        return exception
    }

    /** An occurrence that was changed on its own is cancelled rather than deleted, or its series would bring it back. */
    fun cancel(eventId: Long) {
        resolver.update(event(eventId), ContentValues().apply { put(Events.STATUS, Events.STATUS_CANCELED) }, null, null)
    }

    fun delete(eventId: Long) {
        resolver.delete(event(eventId), null, null)
    }

    fun deleteOccurrence(eventId: Long, begin: Long) {
        resolver.insert(exception(eventId), ContentValues().apply {
            put(Events.ORIGINAL_INSTANCE_TIME, begin)
            put(Events.STATUS, Events.STATUS_CANCELED)
        })
    }

    /** A calendar on the phone alone, for a phone with no account calendar to write to. */
    fun createLocalCalendar(name: String): Long? {
        val uri = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, name)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        return resolver.insert(uri, ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, name)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, name)
            put(Calendars.CALENDAR_DISPLAY_NAME, name)
            put(Calendars.CALENDAR_COLOR, BLACK)
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, name)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.CALENDAR_TIME_ZONE, zone.id)
        })?.let(ContentUris::parseId)
    }

    private fun movedSeries(eventId: Long, draft: EventDraft, opened: EventDraft): EventDraft {
        val first = seriesStart(eventId, opened.allDay) ?: return draft
        val start = first.plus(Duration.between(opened.start, draft.start))
        return draft.copy(start = start, end = start.plus(Duration.between(draft.start, draft.end)))
    }

    private fun seriesStart(eventId: Long, allDay: Boolean): LocalDateTime? =
        resolver.query(event(eventId), arrayOf(Events.DTSTART), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) LocalDateTime.ofInstant(Instant.ofEpochMilli(cursor.getLong(0)), if (allDay) ZoneOffset.UTC else zone) else null
        }

    /** An exception is tied to the start its occurrence had; once the series starts elsewhere or repeats otherwise, it would stand beside the new occurrences. */
    private fun dropExceptions(eventId: Long) {
        resolver.delete(Events.CONTENT_URI, "${Events.ORIGINAL_ID}=?", arrayOf(eventId.toString()))
    }

    /** A synced event may carry several reminders; the form shows one, so they are replaced only when it was changed. */
    private fun replaceReminders(eventId: Long, minutes: Int?) {
        resolver.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID}=?", arrayOf(eventId.toString()))
        minutes?.let { addReminder(eventId, it) }
    }

    /** The provider does not carry a series' reminders over to an exception; the AOSP calendar saves them itself as well. */
    private fun copyReminders(seriesId: Long, exceptionId: Long) {
        val reminders = Reminders.query(resolver, seriesId, arrayOf(Reminders.MINUTES, Reminders.METHOD))?.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getInt(0) to cursor.getInt(1)) }
        }.orEmpty()
        resolver.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID}=?", arrayOf(exceptionId.toString()))
        reminders.forEach { (minutes, method) -> addReminder(exceptionId, minutes, method) }
    }

    private fun addReminder(eventId: Long, minutes: Int, method: Int = Reminders.METHOD_ALERT) {
        resolver.insert(Reminders.CONTENT_URI, ContentValues().apply {
            put(Reminders.EVENT_ID, eventId)
            put(Reminders.MINUTES, minutes)
            put(Reminders.METHOD, method)
        })
    }

    /** The provider takes a repeating event with a duration in place of an end, and refuses one that has both. */
    private fun values(draft: EventDraft) = span(draft).apply {
        put(Events.CALENDAR_ID, draft.calendarId)
        put(Events.TITLE, draft.title)
        put(Events.HAS_ALARM, if (draft.reminder != null) 1 else 0)
        val rule = draft.rule
        if (rule == null) {
            putNull(Events.DURATION)
            putNull(Events.RRULE)
        } else {
            putNull(Events.DTEND)
            put(Events.DURATION, duration(draft))
            put(Events.RRULE, Repeat.written(rule, draft.start.toLocalDate()))
        }
    }

    private fun duration(draft: EventDraft): String =
        if (draft.allDay) "P${ChronoUnit.DAYS.between(draft.start.toLocalDate(), draft.end.toLocalDate()) + 1}D"
        else "P${Duration.between(draft.start, draft.end).seconds.coerceAtLeast(0)}S"

    /** The provider wants an all-day event at midnight UTC with an exclusive end. */
    private fun span(draft: EventDraft) = ContentValues().apply {
        put(Events.ALL_DAY, if (draft.allDay) 1 else 0)
        if (draft.allDay) {
            put(Events.DTSTART, draft.start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            put(Events.DTEND, draft.end.toLocalDate().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            put(Events.EVENT_TIMEZONE, UTC)
        } else {
            put(Events.DTSTART, draft.start.atZone(zone).toInstant().toEpochMilli())
            put(Events.DTEND, draft.end.atZone(zone).toInstant().toEpochMilli())
            put(Events.EVENT_TIMEZONE, zone.id)
        }
    }

    private fun event(eventId: Long) = ContentUris.withAppendedId(Events.CONTENT_URI, eventId)

    private fun exception(eventId: Long) = ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, eventId)

    companion object {
        private const val PREF_DEFAULT_CALENDAR = "default_calendar"
        private const val BLACK = 0xFF000000.toInt()
        private const val UTC = "UTC"

        fun of(context: Context) = EventWriter(context.contentResolver, CalendarClock.zone)

        fun defaultCalendar(context: Context, writable: List<CalendarInfo>): CalendarInfo? {
            val chosen = context.inkPrefs().getLong(PREF_DEFAULT_CALENDAR, -1)
            val hidden = EventStore.hidden(context)
            return writable.firstOrNull { it.id == chosen } ?: writable.firstOrNull { it.id !in hidden } ?: writable.firstOrNull()
        }

        fun setDefaultCalendar(context: Context, calendarId: Long) = context.inkPrefs().edit { putLong(PREF_DEFAULT_CALENDAR, calendarId) }
    }
}
