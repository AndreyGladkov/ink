package io.github.andreygladkov.inkcalendar.event

import android.app.Activity
import android.app.Application
import android.provider.CalendarContract
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.firstOnPages
import io.github.andreygladkov.ink.pages
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkcalendar.FakeCalendarProvider
import io.github.andreygladkov.inkcalendar.Fixtures
import io.github.andreygladkov.inkcalendar.Fixtures.TODAY
import io.github.andreygladkov.inkcalendar.Fixtures.at
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class EventActivityTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var provider: FakeCalendarProvider

    @Before fun setUp() {
        Fixtures.fixNow()
        Fixtures.allow(application)
        provider = FakeCalendarProvider.install()
        provider.calendar(1, "Личный")
        provider.instance(5, at(TODAY, 14), at(TODAY, 15), "Врач", location = "Поликлиника №2", notes = "Взять полис\n", rrule = "FREQ=MONTHLY")
        provider.reminder(5, 60)
        provider.reminder(5, 1440)
    }

    @After fun restore() = Fixtures.restoreClock()

    @Test fun theCardShowsWhenWhereAndWhatRemindsOfTheEvent() {
        val activity = open(5, at(TODAY, 14))
        assertEquals(listOf("Врач", "Четверг, 26 ноября", "14:00–15:00", "Каждый месяц", "Календарь", "Личный", "Место", "Поликлиника №2",
            "Заметки", "Взять полис", "Напоминания", "За 1 час", "За 1 день", "Удалить"), texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun anEventOfAWritableCalendarCanBeEditedAndDeletedOnASecondTap() {
        provider.instance(8, at(TODAY, 18), at(TODAY, 19), "Ужин")
        val activity = open(8, at(TODAY, 18))
        tap(activity, "Изменить")
        val asked = shadowOf(activity).nextStartedActivityForResult
        assertEquals(EditActivity::class.java.name, asked.intent.component?.className)
        val delete = contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == "Удалить" }
        delete.performClick()
        assertEquals(emptyList(), provider.deletedEvents)
        delete.performClick()
        assertEquals(listOf(8L), provider.deletedEvents)
        assertTrue(activity.isFinishing)
    }

    @Test fun longNotesGoOnAcrossPagesToTheirLastWord() {
        val words = (1..900).map { "слово$it" }
        provider.instance(10, at(TODAY, 18), at(TODAY, 19), "Созвон", notes = words.take(700).joinToString(" ") + "\n\n" + words.drop(700).joinToString("\n"))
        val activity = open(10, at(TODAY, 18))
        shadowOf(Looper.getMainLooper()).idle()
        val list = contentRoot(activity).find<InkPagedList>().single()
        val shown = contentRoot(activity).pages().flatMap { page ->
            page.find<InkTextView>().filter { it.text.startsWith("слово") }.onEach { row ->
                val bottom = IntArray(2).also(row::getLocationInWindow)[1] + row.height
                assertTrue(bottom <= IntArray(2).also(list::getLocationInWindow)[1] + list.height, "«${row.text}» ends at $bottom")
            }.flatMap { it.text.split(' ', '\n') }
        }.toList()
        assertEquals(words, shown)
    }

    @Test fun aReadOnlyEventCannotBeChangedHere() {
        provider.calendar(2, "Праздники", accessLevel = CalendarContract.Calendars.CAL_ACCESS_READ)
        provider.instance(9, at(TODAY, 18), at(TODAY, 19), "Новый год", calendarId = 2)
        val activity = open(9, at(TODAY, 18))
        assertTrue(texts(activity).none { it == "Удалить" })
        assertTrue(contentRoot(activity).find<InkButton>().none { it.contentDescription == "Изменить" && it.visibility == View.VISIBLE })
    }

    @Test fun aRepeatingEventIsEditedForThisOccurrenceOrTheWholeSeries() {
        val activity = open(5, at(TODAY, 14))
        assertTrue(texts(activity).none { it == "Только это событие" || it == "Все повторы" })
        tap(activity, "Изменить")
        assertEquals(listOf("Изменить", "Только это событие", "Все повторы"), texts(activity).take(3))
        assertPureBlackAndWhite(render(contentRoot(activity)))
        tap(activity, "Только это событие")
        assertEquals(true, shadowOf(activity).nextStartedActivityForResult.intent.getBooleanExtra("only_this", false))
        tap(activity, "Изменить")
        tap(activity, "Все повторы")
        assertEquals(false, shadowOf(activity).nextStartedActivityForResult.intent.getBooleanExtra("only_this", true))
    }

    @Test fun deletingOneOccurrenceCancelsItAndLeavesTheSeries() {
        val activity = open(5, at(TODAY, 14))
        tap(activity, "Удалить")
        assertEquals(listOf("Удалить", "Только это событие", "Все повторы"), texts(activity).takeLast(3))
        tap(activity, "Только это событие")
        val cancelled = provider.events.values.single()
        assertEquals(listOf<Any?>(5L, at(TODAY, 14), CalendarContract.Events.STATUS_CANCELED),
            listOf(CalendarContract.Events.ORIGINAL_ID, CalendarContract.Events.ORIGINAL_INSTANCE_TIME, CalendarContract.Events.STATUS).map(cancelled::get))
        assertEquals(emptyList(), provider.deletedEvents)
        assertTrue(activity.isFinishing)
    }

    @Test fun anOccurrenceChangedOnItsOwnIsCancelledSoItsSeriesDoesNotBringItBack() {
        provider.instance(12, at(TODAY, 18), at(TODAY, 19), "Врач позже", originalId = 5)
        val activity = open(12, at(TODAY, 18))
        val delete = contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == "Удалить" }
        delete.performClick()
        delete.performClick()
        assertEquals(CalendarContract.Events.STATUS_CANCELED, provider.events.getValue(12).getAsInteger(CalendarContract.Events.STATUS))
        assertEquals(emptyList(), provider.deletedEvents)
        assertTrue(activity.isFinishing)
    }

    @Test fun deletingTheWholeSeriesDeletesTheEvent() {
        val activity = open(5, at(TODAY, 14))
        tap(activity, "Удалить")
        tap(activity, "Все повторы")
        assertEquals(listOf(5L), provider.deletedEvents)
        assertTrue(activity.isFinishing)
    }

    @Test fun anEventNoLongerThereSaysSo() {
        assertTrue(texts(open(5, at(TODAY, 16))).contains("Этого события в календаре больше нет"))
    }

    private fun open(eventId: Long, begin: Long): Activity =
        Robolectric.buildActivity(EventActivity::class.java, EventActivity.intent(application, eventId, begin)).setup().get()

    private fun tap(activity: Activity, label: String) = contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == label || it.contentDescription == label }.performClick()

    private fun texts(activity: Activity) = contentRoot(activity).findOnPages<InkTextView>().map { it.text.toString() }.filter { it.isNotEmpty() && !it.contains(" / ") }.distinct()
}
