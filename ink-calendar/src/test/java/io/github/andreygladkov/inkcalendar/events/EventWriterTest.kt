package io.github.andreygladkov.inkcalendar.events

import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkcalendar.FakeCalendarProvider
import io.github.andreygladkov.inkcalendar.Fixtures.TODAY
import io.github.andreygladkov.inkcalendar.Fixtures.ZONE
import io.github.andreygladkov.inkcalendar.Fixtures.at
import io.github.andreygladkov.inkcalendar.Fixtures.utcDay
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class EventWriterTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val writer = EventWriter(context.contentResolver, ZONE)
    private lateinit var provider: FakeCalendarProvider

    @Before fun setUp() {
        provider = FakeCalendarProvider.install()
    }

    @Test fun aTimedEventIsWrittenInThePhonesZoneWithItsReminder() {
        val id = writer.insert(EventDraft("Врач", false, TODAY.atTime(14, 0), TODAY.atTime(15, 0), 1, 60))!!
        val values = provider.events.getValue(id)
        assertEquals(listOf<Any?>(1L, "Врач", 0, 1, at(TODAY, 14), at(TODAY, 15), "Europe/Moscow"),
            listOf(Events.CALENDAR_ID, Events.TITLE, Events.ALL_DAY, Events.HAS_ALARM, Events.DTSTART, Events.DTEND, Events.EVENT_TIMEZONE).map(values::get))
        assertEquals(listOf(Triple(id, 60, Reminders.METHOD_ALERT)),
            provider.reminders.map { Triple(it[Reminders.EVENT_ID], it[Reminders.MINUTES], it[Reminders.METHOD]) })
    }

    @Test fun anAllDayEventIsWrittenAtMidnightUtcWithItsEndAfterTheLastDay() {
        val id = writer.insert(EventDraft("Поездка", true, TODAY.atStartOfDay(), TODAY.plusDays(2).atStartOfDay(), 1, null))!!
        val values = provider.events.getValue(id)
        assertEquals(listOf<Any?>(1, 0, utcDay(TODAY), utcDay(TODAY.plusDays(3)), "UTC"),
            listOf(Events.ALL_DAY, Events.HAS_ALARM, Events.DTSTART, Events.DTEND, Events.EVENT_TIMEZONE).map(values::get))
        assertEquals(emptyList(), provider.reminders)
    }

    @Test fun remindersAreReplacedOnlyWhenTheFormChangedThem() {
        provider.reminder(7, 10)
        provider.reminder(7, 1440)
        val draft = EventDraft("Врач", false, TODAY.atTime(14, 0), TODAY.atTime(15, 0), 1, 10)
        writer.update(7, draft, draft, reminderChanged = false)
        assertEquals(listOf(10, 1440), provider.reminders.map { it[Reminders.MINUTES] })
        assertEquals("Врач", provider.events.getValue(7).getAsString(Events.TITLE))
        writer.update(7, draft.copy(reminder = 60), draft, reminderChanged = true)
        assertEquals(listOf(60), provider.reminders.map { it[Reminders.MINUTES] })
        writer.delete(7)
        assertEquals(listOf(7L), provider.deletedEvents)
    }

    @Test fun aRepeatingEventIsWrittenWithADurationInPlaceOfAnEndAndAWeekNamesItsDay() {
        val timed = writer.insert(EventDraft("Йога", false, TODAY.atTime(9, 0), TODAY.atTime(10, 30), 1, null, Repeat.WEEK.rule))!!
        val allDay = writer.insert(EventDraft("Отпуск", true, TODAY.atStartOfDay(), TODAY.plusDays(1).atStartOfDay(), 1, null, Repeat.YEAR.rule))!!
        assertEquals(listOf<Any?>(at(TODAY, 9), null, "P5400S", "FREQ=WEEKLY;BYDAY=TH"), timing(timed))
        assertEquals(listOf<Any?>(utcDay(TODAY), null, "P2D", "FREQ=YEARLY"), timing(allDay))
    }

    @Test fun aSeriesKeepsItsFirstDayAndMovesAsMuchAsTheShownOccurrenceWas() {
        provider.event(7, at(TODAY.minusDays(14), 9), "FREQ=WEEKLY;WKST=MO;BYDAY=TH")
        provider.events[50] = ContentValues().apply { put(Events.ORIGINAL_ID, 7L) }
        val opened = EventDraft("Йога", false, TODAY.atTime(9, 0), TODAY.atTime(10, 0), 1, null, "FREQ=WEEKLY;WKST=MO;BYDAY=TH")
        writer.update(7, opened.copy(title = "Йога в зале"), opened, reminderChanged = false)
        assertEquals(listOf<Any?>(at(TODAY.minusDays(14), 9), null, "P3600S", "FREQ=WEEKLY;BYDAY=TH"), timing(7))
        writer.update(7, opened.copy(end = TODAY.atTime(10, 15)), opened, reminderChanged = false)
        assertEquals(true, 50L in provider.events)
        writer.update(7, opened.copy(start = TODAY.plusDays(1).atTime(10, 0), end = TODAY.plusDays(1).atTime(12, 0)), opened, reminderChanged = false)
        assertEquals(listOf<Any?>(at(TODAY.minusDays(13), 10), null, "P7200S", "FREQ=WEEKLY;BYDAY=FR"), timing(7))
        assertEquals(listOf(50L), provider.deletedEvents)
    }

    @Test fun aSeriesThatRepeatsOtherwiseStartsOnTheShownOccurrence() {
        provider.event(7, at(TODAY.minusDays(3), 9), "FREQ=DAILY")
        provider.events[50] = ContentValues().apply { put(Events.ORIGINAL_ID, 7L) }
        val opened = EventDraft("Зарядка", false, TODAY.atTime(9, 0), TODAY.atTime(10, 0), 1, null, "FREQ=DAILY")
        writer.update(7, opened.copy(rule = Repeat.WEEK.rule), opened, reminderChanged = false)
        assertEquals(listOf<Any?>(at(TODAY, 9), null, "P3600S", "FREQ=WEEKLY;BYDAY=TH"), timing(7))
        assertEquals(listOf(50L), provider.deletedEvents)
    }

    @Test fun aSeriesMadeAllDayKeepsItsFirstDay() {
        provider.event(7, at(TODAY.minusDays(3), 9), "FREQ=DAILY")
        val opened = EventDraft("Зарядка", false, TODAY.atTime(9, 0), TODAY.atTime(10, 0), 1, null, "FREQ=DAILY")
        writer.update(7, opened.copy(allDay = true), opened, reminderChanged = false)
        assertEquals(listOf<Any?>(utcDay(TODAY.minusDays(3)), null, "P1D", "FREQ=DAILY"), timing(7))
        val allDay = EventDraft("Отпуск", true, TODAY.atStartOfDay(), TODAY.atStartOfDay(), 1, null, "FREQ=DAILY")
        provider.event(8, utcDay(TODAY.minusDays(3)), "FREQ=DAILY")
        writer.update(8, allDay.copy(allDay = false, start = TODAY.atTime(9, 0), end = TODAY.atTime(10, 0)), allDay, reminderChanged = false)
        assertEquals(listOf<Any?>(at(TODAY.minusDays(3), 9), null, "P3600S", "FREQ=DAILY"), timing(8))
    }

    @Test fun anOccurrenceChangedOnItsOwnKeepsTheRemindersOfItsSeries() {
        provider.reminder(7, 10)
        provider.reminder(7, 1440, Reminders.METHOD_EMAIL)
        val draft = EventDraft("Стендап позже", false, TODAY.atTime(11, 0), TODAY.atTime(11, 30), 1, 10, "FREQ=DAILY")
        val exception = writer.updateOccurrence(7, at(TODAY, 9), draft, reminderChanged = false)!!
        assertEquals(listOf(Triple(exception, 10, Reminders.METHOD_ALERT), Triple(exception, 1440, Reminders.METHOD_EMAIL)),
            provider.reminders.filter { it[Reminders.EVENT_ID] == exception }.map { Triple(it[Reminders.EVENT_ID], it[Reminders.MINUTES], it[Reminders.METHOD]) })
        writer.cancel(exception)
        assertEquals(Events.STATUS_CANCELED, provider.events.getValue(exception).getAsInteger(Events.STATUS))
        assertEquals(emptyList(), provider.deletedEvents)
    }

    @Test fun aSeriesThatStopsRepeatingStaysWhereTheShownOccurrenceIs() {
        provider.event(7, at(TODAY.minusDays(14), 9), "FREQ=DAILY")
        val opened = EventDraft("Зарядка", false, TODAY.atTime(9, 0), TODAY.atTime(10, 0), 1, null, "FREQ=DAILY")
        writer.update(7, opened.copy(rule = null), opened, reminderChanged = false)
        assertEquals(listOf<Any?>(at(TODAY, 9), at(TODAY, 10), null, null), timing(7))
    }

    @Test fun aRuleTheScreenDoesNotOfferIsKeptWordForWord() {
        provider.event(7, at(TODAY, 9), "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE")
        val opened = EventDraft("Бассейн", false, TODAY.atTime(9, 0), TODAY.atTime(10, 0), 1, null, "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE")
        writer.update(7, opened.copy(start = TODAY.atTime(8, 0)), opened, reminderChanged = false)
        assertEquals(listOf<Any?>(at(TODAY, 8), null, "P7200S", "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE"), timing(7))
    }

    @Test fun oneOccurrenceIsChangedOrCancelledAsAnExceptionToItsSeries() {
        provider.reminder(7, 10)
        val draft = EventDraft("Стендап позже", false, TODAY.atTime(11, 0), TODAY.atTime(11, 30), 1, 60, "FREQ=DAILY")
        val exception = writer.updateOccurrence(7, at(TODAY, 9), draft, reminderChanged = true)!!
        val values = provider.events.getValue(exception)
        assertEquals(listOf<Any?>(7L, at(TODAY, 9), "Стендап позже", at(TODAY, 11), at(TODAY, 11) + 30 * 60_000),
            listOf(Events.ORIGINAL_ID, Events.ORIGINAL_INSTANCE_TIME, Events.TITLE, Events.DTSTART, Events.DTEND).map(values::get))
        assertEquals(false, values.containsKey(Events.RRULE))
        assertEquals(listOf(7L to 10, exception to 60), provider.reminders.map { it[Reminders.EVENT_ID] to it[Reminders.MINUTES] })
        writer.deleteOccurrence(7, at(TODAY.plusDays(1), 9))
        val cancelled = provider.events.values.last()
        assertEquals(listOf<Any?>(7L, at(TODAY.plusDays(1), 9), Events.STATUS_CANCELED),
            listOf(Events.ORIGINAL_ID, Events.ORIGINAL_INSTANCE_TIME, Events.STATUS).map(cancelled::get))
        assertEquals(emptyList(), provider.deletedEvents)
    }

    @Test fun aLocalCalendarIsMadeAsItsOwnSyncAdapterAndBecomesTheDefault() {
        writer.createLocalCalendar("Телефон")
        val calendars = EventStore.of(context).writableCalendars()
        assertEquals(listOf("Телефон"), calendars.map { it.name })
        assertEquals(calendars.single(), EventWriter.defaultCalendar(context, calendars))
    }

    @Test fun theDefaultCalendarIsTheLastUsedThenOneNotHidden() {
        val calendars = listOf(CalendarInfo(1, "Личный", "a", true), CalendarInfo(2, "Работа", "b", true))
        EventStore.setShown(context, 1, false)
        assertEquals(2L, EventWriter.defaultCalendar(context, calendars)?.id)
        EventWriter.setDefaultCalendar(context, 1)
        assertEquals(1L, EventWriter.defaultCalendar(context, calendars)?.id)
    }

    private fun timing(id: Long): List<Any?> = provider.events.getValue(id).let { values ->
        listOf(Events.DTSTART, Events.DTEND, Events.DURATION, Events.RRULE).map(values::get)
    }
}
