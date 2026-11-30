package io.github.andreygladkov.inkcalendar.event

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import android.view.View
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkDateActivity
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkTimeActivity
import io.github.andreygladkov.inkcalendar.FakeCalendarProvider
import io.github.andreygladkov.inkcalendar.Fixtures
import io.github.andreygladkov.inkcalendar.Fixtures.TODAY
import io.github.andreygladkov.inkcalendar.Fixtures.at
import io.github.andreygladkov.inkcalendar.Fixtures.utcDay
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class EditActivityTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var provider: FakeCalendarProvider

    @Before fun setUp() {
        Fixtures.fixNow()
        Fixtures.allow(application)
        provider = FakeCalendarProvider.install()
        provider.calendar(1, "Личный")
        provider.calendar(2, "Работа", account = "work@example.org")
    }

    @After fun restore() = Fixtures.restoreClock()

    @Test fun aNewEventStartsAtTheNextHourOfTheChosenDayAndLastsAnHour() {
        val activity = create(TODAY.plusDays(1))
        assertTrue(texts(activity).containsAll(listOf("Новое событие", "Пт, 27 нояб.", "13:00", "14:00", "Личный", "Работа")))
        assertTrue(button(activity, "Личный").isSelected)
        contentRoot(activity).find<InkEditText>().single().setText("Врач")
        button(activity, "Работа").performClick()
        button(activity, "1 час").performClick()
        back(activity)
        val values = provider.events.values.single()
        assertEquals(listOf<Any?>("Врач", 2L, at(TODAY.plusDays(1), 13), at(TODAY.plusDays(1), 14)),
            listOf(Events.TITLE, Events.CALENDAR_ID, Events.DTSTART, Events.DTEND).map(values::get))
        assertEquals(listOf(60), provider.reminders.map { it[Reminders.MINUTES] })
        assertEquals(at(TODAY.plusDays(1), 13), EditActivity.savedBegin(shadowOf(activity).resultIntent))
        assertTrue(activity.isFinishing)
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun movingTheStartKeepsTheLengthAndAnEndBeforeTheStartIsNotSaved() {
        val activity = create(TODAY)
        pick(activity, "13:00", InkTimeActivity::class.java, Intent().putExtra("time", LocalTime.of(9, 30).toSecondOfDay()))
        assertTrue(texts(activity).containsAll(listOf("9:30", "10:30")))
        pick(activity, "10:30", InkTimeActivity::class.java, Intent().putExtra("time", LocalTime.of(8, 0).toSecondOfDay()))
        back(activity)
        assertTrue(texts(activity).contains("Событие кончается раньше, чем начинается"))
        assertTrue(provider.events.isEmpty())
        assertFalse(activity.isFinishing)
        back(activity)
        assertTrue(provider.events.isEmpty())
        assertTrue(activity.isFinishing)
    }

    @Test fun aNewEventLeftUntouchedIsNotMade() {
        val activity = create(TODAY)
        back(activity)
        assertTrue(provider.events.isEmpty())
        assertTrue(activity.isFinishing)
    }

    @Test fun aNewEventWhoseEditsAreUndoneAfterRecreationIsNotMade() {
        val controller = Robolectric.buildActivity(EditActivity::class.java, EditActivity.create(application, TODAY)).setup()
        button(controller.get(), "1 час").performClick()
        controller.recreate()
        button(controller.get(), "Нет").performClick()
        back(controller.get())
        assertTrue(provider.events.isEmpty())
    }

    @Test fun aDoubleBackMakesTheEventOnce() {
        val activity = create(TODAY)
        contentRoot(activity).find<InkEditText>().single().setText("Врач")
        back(activity)
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertEquals(1, provider.events.size)
    }

    @Test fun anEventOnlyLookedAtIsNotWrittenBack() {
        provider.instance(7, at(TODAY, 9), at(TODAY, 10), "Стендап ", calendarId = 2)
        val activity = Robolectric.buildActivity(EditActivity::class.java, EditActivity.edit(application, 7, at(TODAY, 9))).setup().get()
        back(activity)
        assertFalse(7L in provider.events)
        assertTrue(activity.isFinishing)
    }

    @Test fun anEndChangedAfterARefusalIsCheckedAgain() {
        val activity = create(TODAY)
        pick(activity, "14:00", InkTimeActivity::class.java, Intent().putExtra("time", LocalTime.of(8, 0).toSecondOfDay()))
        back(activity)
        pick(activity, "8:00", InkTimeActivity::class.java, Intent().putExtra("time", LocalTime.of(9, 0).toSecondOfDay()))
        back(activity)
        assertFalse(activity.isFinishing)
        assertTrue(texts(activity).contains("Событие кончается раньше, чем начинается"))
    }

    @Test fun anAllDayEventHidesTheTimesAndTakesItsDates() {
        val activity = create(TODAY)
        button(activity, "Вкл").performClick()
        assertTrue(contentRoot(activity).find<InkButton>().none { it.text.toString() == "13:00" && it.visibility == View.VISIBLE })
        pick(activity, "Чт, 26 нояб.", InkDateActivity::class.java, Intent().putExtra("date", TODAY.plusDays(1).toEpochDay()), index = 1)
        back(activity)
        val values = provider.events.values.single()
        assertEquals(listOf<Any?>(1, utcDay(TODAY), utcDay(TODAY.plusDays(2))), listOf(Events.ALL_DAY, Events.DTSTART, Events.DTEND).map(values::get))
    }

    @Test fun withNowhereToWriteALocalCalendarIsMade() {
        provider.calendars.clear()
        provider.calendar(3, "Праздники", accessLevel = android.provider.CalendarContract.Calendars.CAL_ACCESS_READ)
        val activity = create(TODAY)
        contentRoot(activity).find<InkEditText>().single().setText("Врач")
        back(activity)
        val local = provider.calendars.single { it[android.provider.CalendarContract.Calendars.CALENDAR_DISPLAY_NAME] == "Телефон" }
        assertEquals(local[android.provider.CalendarContract.Calendars._ID], provider.events.values.single().get(Events.CALENDAR_ID))
    }

    @Test fun anEventIsEditedInPlaceKeepingRemindersItDidNotShow() {
        provider.instance(7, at(TODAY, 9), at(TODAY, 10), "Стендап", calendarId = 2)
        provider.reminder(7, 10)
        provider.reminder(7, 1440)
        val activity = Robolectric.buildActivity(EditActivity::class.java, EditActivity.edit(application, 7, at(TODAY, 9))).setup().get()
        assertEquals("Стендап", contentRoot(activity).find<InkEditText>().single().text.toString())
        assertTrue(button(activity, "10 мин").isSelected)
        assertTrue(texts(activity).none { it == "Личный" })
        contentRoot(activity).find<InkEditText>().single().setText("Планёрка")
        back(activity)
        assertEquals("Планёрка", provider.events.getValue(7).getAsString(Events.TITLE))
        assertEquals(listOf(10, 1440), provider.reminders.map { it[Reminders.MINUTES] })
    }

    private fun create(date: java.time.LocalDate): Activity =
        Robolectric.buildActivity(EditActivity::class.java, EditActivity.create(application, date)).setup().get()

    private fun pick(activity: Activity, label: String, picker: Class<*>, result: Intent, index: Int = 0) {
        contentRoot(activity).find<InkButton>().filter { it.text.toString() == label }[index].performClick()
        val asked = shadowOf(activity).nextStartedActivityForResult
        assertEquals(picker.name, asked.intent.component?.className)
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, result)
    }

    private fun back(activity: Activity) = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Назад" }.performClick()

    private fun button(activity: Activity, label: String) = contentRoot(activity).find<InkButton>().single { it.text.toString() == label }

    private fun texts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.visibility == View.VISIBLE }.map { it.text.toString() }
}
