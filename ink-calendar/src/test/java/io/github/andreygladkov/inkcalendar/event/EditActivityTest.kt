package io.github.andreygladkov.inkcalendar.event

import android.app.Activity
import android.app.Application
import android.graphics.Rect
import android.os.Looper
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ScrollView
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.typeDigits
import io.github.andreygladkov.ink.ui.DayCell
import io.github.andreygladkov.ink.ui.DigitField
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkToggleRow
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
        assertTrue(texts(activity).containsAll(listOf("Новое событие", "Пт, 27 нояб., 13:00", "Пт, 27 нояб., 14:00", "Личный", "Без напоминания")))
        assertFalse(texts(activity).contains("Работа"))
        assertFalse(icon(activity, "Убрать напоминание").isShown)
        assertPureBlackAndWhite(render(contentRoot(activity)))
        contentRoot(activity).find<InkEditText>().single().setText("Врач")
        icon(activity, "Выбрать календарь").performClick()
        assertTrue(button(activity, "Личный").isBold)
        assertFalse(button(activity, "Работа").isBold)
        assertFalse(button(activity, "Работа").isBordered)
        assertPureBlackAndWhite(render(contentRoot(activity)))
        button(activity, "Работа").performClick()
        assertTrue(texts(activity).contains("Работа"))
        assertTrue(contentRoot(activity).find<InkButton>().none { it.text.toString() == "Личный" })
        icon(activity, "Задать напоминание").performClick()
        button(activity, "1 час").performClick()
        assertTrue(texts(activity).contains("За 1 час"))
        assertTrue(icon(activity, "Убрать напоминание").isShown)
        save(activity)
        val values = provider.events.values.single()
        assertEquals(listOf<Any?>("Врач", 2L, at(TODAY.plusDays(1), 13), at(TODAY.plusDays(1), 14)),
            listOf(Events.TITLE, Events.CALENDAR_ID, Events.DTSTART, Events.DTEND).map(values::get))
        assertEquals(listOf(60), provider.reminders.map { it[Reminders.MINUTES] })
        assertEquals(at(TODAY.plusDays(1), 13), EditActivity.savedBegin(shadowOf(activity).resultIntent))
        assertTrue(activity.isFinishing)
    }

    @Test fun movingTheStartKeepsTheLengthAndAnEndBeforeTheStartIsNotSaved() {
        val activity = create(TODAY)
        typeTime(activity, "Время начала", "0930")
        done(activity)
        assertTrue(texts(activity).containsAll(listOf("Чт, 26 нояб., 9:30", "Чт, 26 нояб., 10:30")))
        typeTime(activity, "Время конца", "0800")
        save(activity)
        assertTrue(texts(activity).contains("Событие кончается раньше, чем начинается"))
        assertTrue(provider.events.isEmpty())
        assertFalse(activity.isFinishing)
        save(activity)
        assertTrue(provider.events.isEmpty())
        assertTrue(activity.isFinishing)
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun aRefusalIsShownUnderTheEndWhereverTheFormWasScrolled() {
        val activity = create(TODAY)
        typeTime(activity, "Время конца", "0800")
        done(activity)
        val scroll = contentRoot(activity).find<ScrollView>().single()
        for (from in listOf(0, 10_000)) {
            layOutSmall(activity)
            scroll.scrollTo(0, from)
            save(activity)
            layOutSmall(activity)
            val error = contentRoot(activity).find<InkTextView>().single { it.text.toString() == "Событие кончается раньше, чем начинается" }
            val visible = Rect()
            assertTrue(error.getGlobalVisibleRect(visible) && visible.height() == error.height, "from $from: $visible of ${error.height}")
            icon(activity, "Задать напоминание").performClick()
        }
    }

    @Test fun theHeaderNamesTheFieldWhosePickerIsOpen() {
        val activity = create(TODAY)
        icon(activity, "Дата конца").performClick()
        assertFalse(texts(activity).contains("Новое событие"))
        assertEquals(2, texts(activity).count { it == "Конец" })
        icon(activity, "Время начала").performClick()
        assertEquals(2, texts(activity).count { it == "Начало" })
        icon(activity, "Время начала").performClick()
        assertTrue(texts(activity).contains("Новое событие"))
    }

    @Test fun aNewEventLeftUntouchedIsNotMade() {
        val activity = create(TODAY)
        save(activity)
        assertTrue(provider.events.isEmpty())
        assertTrue(activity.isFinishing)
    }

    @Test fun aNewEventCancelledWithATitleIsNotMade() {
        val activity = create(TODAY)
        contentRoot(activity).find<InkEditText>().single().setText("Врач")
        icon(activity, "Отмена").performClick()
        assertTrue(provider.events.isEmpty())
        assertTrue(activity.isFinishing)
    }

    @Test fun cancelInAPickerClosesOnlyThePicker() {
        val activity = create(TODAY)
        contentRoot(activity).find<InkEditText>().single().setText("Врач")
        icon(activity, "Время начала").performClick()
        icon(activity, "Отмена").performClick()
        assertFalse(activity.isFinishing)
        assertTrue(digits(activity).isEmpty())
        assertEquals("Врач", contentRoot(activity).find<InkEditText>().single().text.toString())
        icon(activity, "Отмена").performClick()
        assertTrue(activity.isFinishing)
    }

    @Test fun aNewEventWhoseEditsAreUndoneAfterRecreationIsNotMade() {
        val controller = Robolectric.buildActivity(EditActivity::class.java, EditActivity.create(application, TODAY)).setup()
        icon(controller.get(), "Задать напоминание").performClick()
        button(controller.get(), "1 час").performClick()
        controller.recreate()
        icon(controller.get(), "Убрать напоминание").performClick()
        save(controller.get())
        assertTrue(provider.events.isEmpty())
    }

    @Test fun aDoubleBackMakesTheEventOnce() {
        val activity = create(TODAY)
        contentRoot(activity).find<InkEditText>().single().setText("Врач")
        save(activity)
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertEquals(1, provider.events.size)
    }

    @Test fun anEventOnlyLookedAtIsNotWrittenBack() {
        provider.instance(7, at(TODAY, 9), at(TODAY, 10), "Стендап ", calendarId = 2)
        val activity = Robolectric.buildActivity(EditActivity::class.java, EditActivity.edit(application, 7, at(TODAY, 9))).setup().get()
        save(activity)
        assertFalse(7L in provider.events)
        assertTrue(activity.isFinishing)
    }

    @Test fun anEndChangedAfterARefusalIsCheckedAgain() {
        val activity = create(TODAY)
        typeTime(activity, "Время конца", "0800")
        save(activity)
        typeTime(activity, "Время конца", "0900")
        save(activity)
        assertFalse(activity.isFinishing)
        assertTrue(texts(activity).contains("Событие кончается раньше, чем начинается"))
    }

    @Test fun anAllDayEventHidesTheTimesAndTakesItsDates() {
        val activity = create(TODAY)
        contentRoot(activity).find<InkToggleRow>().single { it.contentDescription == "Весь день" }.performClick()
        assertFalse(icon(activity, "Время начала").isShown)
        assertFalse(icon(activity, "Время конца").isShown)
        assertEquals(2, texts(activity).count { it == "Чт, 26 нояб." })
        icon(activity, "Дата конца").performClick()
        day(activity, TODAY.plusDays(1)).performClick()
        save(activity)
        val values = provider.events.values.single()
        assertEquals(listOf<Any?>(1, utcDay(TODAY), utcDay(TODAY.plusDays(2))), listOf(Events.ALL_DAY, Events.DTSTART, Events.DTEND).map(values::get))
    }

    @Test fun withNowhereToWriteALocalCalendarIsMade() {
        provider.calendars.clear()
        provider.calendar(3, "Праздники", accessLevel = android.provider.CalendarContract.Calendars.CAL_ACCESS_READ)
        val activity = create(TODAY)
        contentRoot(activity).find<InkEditText>().single().setText("Врач")
        save(activity)
        val local = provider.calendars.single { it[android.provider.CalendarContract.Calendars.CALENDAR_DISPLAY_NAME] == "Телефон" }
        assertEquals(local[android.provider.CalendarContract.Calendars._ID], provider.events.values.single().get(Events.CALENDAR_ID))
    }

    @Test fun anEventIsEditedInPlaceKeepingRemindersItDidNotShow() {
        provider.instance(7, at(TODAY, 9), at(TODAY, 10), "Стендап", calendarId = 2)
        provider.reminder(7, 10)
        provider.reminder(7, 1440)
        val activity = Robolectric.buildActivity(EditActivity::class.java, EditActivity.edit(application, 7, at(TODAY, 9))).setup().get()
        assertEquals("Стендап", contentRoot(activity).find<InkEditText>().single().text.toString())
        assertTrue(texts(activity).contains("За 10 минут"))
        assertTrue(texts(activity).none { it == "Работа" })
        assertTrue(contentRoot(activity).find<InkButton>().none { it.contentDescription == "Выбрать календарь" })
        icon(activity, "Изменить напоминание").performClick()
        assertTrue(button(activity, "10 мин").isSelected)
        contentRoot(activity).find<InkEditText>().single().setText("Планёрка")
        save(activity)
        assertEquals("Планёрка", provider.events.getValue(7).getAsString(Events.TITLE))
        assertEquals(listOf(10, 1440), provider.reminders.map { it[Reminders.MINUTES] })
    }

    @Test fun aNewEventIsMadeToRepeatFromTheRepeatLine() {
        val activity = create(TODAY.plusDays(1))
        assertTrue(texts(activity).contains("Не повторяется"))
        assertFalse(icon(activity, "Не повторять").isShown)
        icon(activity, "Задать повтор").performClick()
        assertTrue(listOf("День", "Будни", "Неделя", "Месяц", "Год").all { button(activity, it).isShown })
        assertPureBlackAndWhite(render(contentRoot(activity)))
        button(activity, "Неделя").performClick()
        assertTrue(texts(activity).contains("Каждую неделю"))
        assertTrue(icon(activity, "Не повторять").isShown)
        contentRoot(activity).find<InkEditText>().single().setText("Йога")
        save(activity)
        val values = provider.events.values.single()
        assertEquals(listOf<Any?>(at(TODAY.plusDays(1), 13), null, "P3600S", "FREQ=WEEKLY;BYDAY=FR"),
            listOf(Events.DTSTART, Events.DTEND, Events.DURATION, Events.RRULE).map(values::get))
    }

    @Test fun aSeriesThatStopsRepeatingStaysOnTheShownDay() {
        provider.instance(7, at(TODAY, 9), at(TODAY, 10), "Зарядка", rrule = "FREQ=DAILY")
        provider.event(7, at(TODAY.minusDays(3), 9), "FREQ=DAILY")
        val activity = Robolectric.buildActivity(EditActivity::class.java, EditActivity.edit(application, 7, at(TODAY, 9))).setup().get()
        assertTrue(texts(activity).contains("Каждый день"))
        icon(activity, "Изменить повтор").performClick()
        assertTrue(button(activity, "День").isSelected)
        icon(activity, "Не повторять").performClick()
        assertTrue(texts(activity).contains("Не повторяется"))
        save(activity)
        assertEquals(listOf<Any?>(at(TODAY, 9), at(TODAY, 10), null), listOf(Events.DTSTART, Events.DTEND, Events.RRULE).map(provider.events.getValue(7)::get))
    }

    @Test fun oneOccurrenceIsChangedApartFromItsSeriesAndHasNoRepeatOfItsOwn() {
        provider.instance(7, at(TODAY, 9), at(TODAY, 10), "Зарядка", rrule = "FREQ=DAILY")
        val activity = Robolectric.buildActivity(EditActivity::class.java, EditActivity.edit(application, 7, at(TODAY, 9), onlyThis = true)).setup().get()
        assertTrue(texts(activity).none { it == "Повтор" || it == "Каждый день" })
        contentRoot(activity).find<InkEditText>().single().setText("Зарядка в парке")
        save(activity)
        val (id, values) = provider.events.entries.single()
        assertEquals(listOf<Any?>(7L, at(TODAY, 9), "Зарядка в парке"),
            listOf(Events.ORIGINAL_ID, Events.ORIGINAL_INSTANCE_TIME, Events.TITLE).map(values::get))
        assertEquals(id, EditActivity.savedEvent(shadowOf(activity).resultIntent))
    }

    @Test fun aTimeIsChosenOnTheEventScreenItself() {
        val activity = create(TODAY)
        icon(activity, "Время начала").performClick()
        assertEquals(null, shadowOf(activity).nextStartedActivityForResult)
        assertTrue(icon(activity, "Время начала").isSelected)
        assertEquals("13:00", digits(activity).single().text.toString())
        assertPureBlackAndWhite(render(contentRoot(activity)))
        icon(activity, "Время начала").performClick()
        assertTrue(digits(activity).isEmpty())
        assertFalse(icon(activity, "Время начала").isSelected)
    }

    @Test fun openingTheOtherTimeTakesTheOneTypedSoFar() {
        val activity = create(TODAY)
        typeTime(activity, "Время конца", "1530")
        icon(activity, "Время начала").performClick()
        assertTrue(texts(activity).contains("Чт, 26 нояб., 15:30"))
        assertTrue(icon(activity, "Время начала").isSelected)
        assertFalse(icon(activity, "Время конца").isSelected)
    }

    @Test fun aStartDayIsChosenInAMonthUnderTheStartAndTheEndMovesWithIt() {
        val activity = create(TODAY)
        icon(activity, "Дата начала").performClick()
        assertTrue(icon(activity, "Дата начала").isSelected)
        assertEquals(null, shadowOf(activity).nextStartedActivityForResult)
        assertPureBlackAndWhite(render(contentRoot(activity)))
        day(activity, TODAY.plusDays(2)).performClick()
        assertTrue(texts(activity).containsAll(listOf("Сб, 28 нояб., 13:00", "Сб, 28 нояб., 14:00")))
        assertTrue(contentRoot(activity).find<DayCell>().isEmpty())
    }

    @Test fun aTimeThatDoesNotExistKeepsThePickerOpenInsteadOfLeaving() {
        val activity = create(TODAY)
        typeTime(activity, "Время начала", "2500")
        save(activity)
        assertFalse(activity.isFinishing)
        assertTrue(texts(activity).contains("Такого времени нет"))
        assertEquals(1, digits(activity).size)
        assertTrue(provider.events.isEmpty())
    }

    @Test fun aTimeBeingTypedIsKeptWhenTheScreenIsRecreated() {
        val controller = Robolectric.buildActivity(EditActivity::class.java, EditActivity.create(application, TODAY)).setup()
        typeTime(controller.get(), "Время конца", "1600")
        controller.recreate()
        assertEquals("16:00", digits(controller.get()).single().text.toString())
        done(controller.get())
        assertTrue(texts(controller.get()).contains("Чт, 26 нояб., 16:00"))
    }

    private fun create(date: java.time.LocalDate): Activity =
        Robolectric.buildActivity(EditActivity::class.java, EditActivity.create(application, date)).setup().get()

    private fun layOutSmall(activity: Activity) = repeat(2) {
        render(contentRoot(activity), SMALL_WIDTH, SMALL_HEIGHT)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun typeTime(activity: Activity, description: String, digits: String) {
        icon(activity, description).performClick()
        contentRoot(activity).typeDigits(digits)
    }

    private fun done(activity: Activity) = digits(activity).single().onCreateInputConnection(EditorInfo()).performEditorAction(EditorInfo.IME_ACTION_DONE)

    private fun digits(activity: Activity) = contentRoot(activity).find<DigitField>()

    private fun save(activity: Activity) = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Сохранить" }.performClick()

    private fun icon(activity: Activity, description: String) = contentRoot(activity).find<InkButton>().single { it.contentDescription == description }

    private fun day(activity: Activity, date: java.time.LocalDate) = contentRoot(activity).find<DayCell>().single { it.contentDescription == date.toString() }

    private fun button(activity: Activity, label: String) = contentRoot(activity).find<InkButton>().single { it.text.toString() == label }

    private fun texts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.visibility == View.VISIBLE }.map { it.text.toString() }
}
