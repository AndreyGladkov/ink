package io.github.andreygladkov.inktasks.task

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.provider.Settings
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.letQuestionBeRead
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.typeDigits
import io.github.andreygladkov.ink.ui.DayCell
import io.github.andreygladkov.ink.ui.DigitField
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkScrollPager
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inktasks.Fixtures
import io.github.andreygladkov.inktasks.MainActivity
import io.github.andreygladkov.inktasks.remind.ReminderNotifications
import io.github.andreygladkov.inktasks.store.TaskLists
import io.github.andreygladkov.inktasks.tasks.TaskRef
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class TaskActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val home = "# Дом\n- [ ] Купить молоко 📅 2026-11-25\n\t2,5%\n\t- [ ] Заодно хлеб\n- [ ] Полить цветы\n- [x] Позвонить маме ✅ 2026-11-23\n"
    private val milk = TaskRef("- [ ] Купить молоко 📅 2026-11-25", 0)

    @Before fun setUp() {
        Fixtures.fixToday()
        Fixtures.write(context, "Дом", home)
    }

    @After fun restore() = Fixtures.restoreClock()

    @Test fun aTaskShowsItsFieldsDateAndSubtasks() {
        val activity = edit(milk).get()
        assertEquals("Купить молоко", fields(activity)[0].text.toString())
        assertEquals("2,5%", fields(activity)[1].text.toString())
        assertTrue(texts(activity).contains("Завтра, 25 нояб."))
        assertTrue(icon(activity, "Изменить срок").isShown)
        assertTrue(icon(activity, "Убрать срок").isShown)
        assertTrue(icon(activity, "Задать повтор").isShown)
        assertFalse(icon(activity, "Не повторять").isShown)
        assertTrue(buttons(activity).none { it.text.toString() in listOf("Сегодня", "Завтра", "Неделя", "Не повторять") })
        assertTrue(buttons(activity).any { it.text.toString() == "Заодно хлеб" })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun aNewTaskIsWrittenAtTheTopWhenTheScreenIsLeft() {
        val controller = create()
        fields(controller.get())[0].setText("Вынести мусор")
        fields(controller.get())[1].setText("до восьми")
        pickDue(controller.get(), "Задать срок", LocalDate.of(2026, 12, 1))
        controller.pause()
        assertEquals("# Дом\n- [ ] Вынести мусор 📅 2026-12-01\n\tдо восьми\n- [ ] Купить молоко", Fixtures.read(context, "Дом").substringBefore(" 📅 2026-11-25"))
    }

    @Test fun cancelPutsBackTheFieldsAlreadyWrittenAndSitsRightOfSave() {
        val activity = edit(milk).get()
        fields(activity)[0].setText("Купить кефир")
        pickDue(activity, "Изменить срок", LocalDate.of(2026, 12, 1))
        assertTrue(Fixtures.read(context, "Дом").contains("Купить кефир 📅 2026-12-01"))
        val cancel = icon(activity, "Отмена")
        val save = icon(activity, "Сохранить")
        render(contentRoot(activity))
        assertTrue(IntArray(2).also(save::getLocationInWindow)[0] < IntArray(2).also(cancel::getLocationInWindow)[0])
        cancel.performClick()
        assertTrue(activity.isFinishing)
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun cancelTakesBackANewTaskAlreadyWritten() {
        val controller = create()
        fields(controller.get())[0].setText("Вынести мусор")
        pickDue(controller.get(), "Задать срок", LocalDate.of(2026, 12, 1))
        assertTrue(Fixtures.read(context, "Дом").contains("Вынести мусор"))
        icon(controller.get(), "Отмена").performClick()
        controller.pause()
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun aNewTaskWithoutATitleIsNotWritten() {
        val controller = create()
        pickDue(controller.get(), "Задать срок", LocalDate.of(2026, 11, 24))
        controller.pause()
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun editsChangeOnlyTheTasksLines() {
        val controller = edit(milk)
        fields(controller.get())[0].setText("Купить кефир")
        fields(controller.get())[1].setText("1%\nбез сахара")
        controller.pause()
        assertEquals(home.replace("Купить молоко", "Купить кефир").replace("\t2,5%\n", "\t1%\n\tбез сахара\n"), Fixtures.read(context, "Дом"))
    }

    @Test fun anEmptyTitleDoesNotReplaceTheOldOne() {
        val controller = edit(milk)
        fields(controller.get())[0].setText("  ")
        controller.pause()
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun theDueDateIsChangedInAMonthUnderItAndRemovedByItsBin() {
        val activity = edit(milk).get()
        pickDue(activity, "Изменить срок", LocalDate.of(2026, 11, 24))
        assertTrue("- [ ] Купить молоко 📅 2026-11-24\n" in Fixtures.read(context, "Дом"))
        assertTrue(texts(activity).contains("Сегодня, 24 нояб."))
        icon(activity, "Убрать срок").performClick()
        assertTrue("- [ ] Купить молоко\n" in Fixtures.read(context, "Дом"))
        assertTrue(texts(activity).contains("Без срока"))
        assertFalse(icon(activity, "Убрать срок").isShown)
        assertTrue(icon(activity, "Задать срок").isShown)
    }

    @Test fun aRepeatIsChosenByButtonsAndATaskWithoutADateGetsToday() {
        val flowers = TaskRef("- [ ] Полить цветы", 0)
        val activity = edit(flowers).get()
        assertTrue(texts(activity).contains("Не повторяется"))
        assertFalse(icon(activity, "Не повторять").isShown)
        pickRepeat(activity, "Задать повтор", "Неделя")
        assertTrue("- [ ] Полить цветы 🔁 every week 📅 2026-11-24\n" in Fixtures.read(context, "Дом"))
        assertTrue(texts(activity).contains("Каждую неделю"))
        assertTrue(buttons(activity).none { it.text.toString() == "Неделя" })
        icon(activity, "Изменить повтор").performClick()
        assertTrue(button(activity, "Неделя").isSelected)
        assertPureBlackAndWhite(render(contentRoot(activity)))
        button(activity, "Будни").performClick()
        assertTrue("- [ ] Полить цветы 🔁 every weekday 📅 2026-11-24\n" in Fixtures.read(context, "Дом"))
        icon(activity, "Не повторять").performClick()
        assertTrue("- [ ] Полить цветы 📅 2026-11-24\n" in Fixtures.read(context, "Дом"))
        assertTrue(texts(activity).contains("Не повторяется"))
    }

    @Test fun aRepeatOnATaskWithOnlyAReminderIsDueOnTheReminderDay() {
        Fixtures.write(context, "Дом", "- [ ] Позвонить в банк ⏰ 2026-11-28 10:00\n")
        val activity = edit(TaskRef("- [ ] Позвонить в банк ⏰ 2026-11-28 10:00", 0)).get()
        pickRepeat(activity, "Задать повтор", "Неделя")
        assertEquals("- [ ] Позвонить в банк ⏰ 2026-11-28 10:00 🔁 every week 📅 2026-11-28\n", Fixtures.read(context, "Дом"))
    }

    @Test fun removingTheDueDateRemovesTheRepeat() {
        val activity = edit(milk).get()
        pickRepeat(activity, "Задать повтор", "Месяц")
        assertTrue("- [ ] Купить молоко 🔁 every month 📅 2026-11-25\n" in Fixtures.read(context, "Дом"))
        icon(activity, "Убрать срок").performClick()
        assertTrue("- [ ] Купить молоко\n" in Fixtures.read(context, "Дом"))
        assertTrue(texts(activity).contains("Не повторяется"))
    }

    @Test fun aRepeatFromTheScheduledDateOutlivesTheDueDate() {
        Fixtures.write(context, "Дом", "- [ ] Зал 🔁 every week ⏳ 2026-11-30 📅 2026-12-01\n")
        val activity = edit(TaskRef("- [ ] Зал 🔁 every week ⏳ 2026-11-30 📅 2026-12-01", 0)).get()
        icon(activity, "Убрать срок").performClick()
        assertEquals("- [ ] Зал 🔁 every week ⏳ 2026-11-30\n", Fixtures.read(context, "Дом"))
        pickRepeat(activity, "Изменить повтор", "День")
        assertEquals("- [ ] Зал 🔁 every day ⏳ 2026-11-30\n", Fixtures.read(context, "Дом"))
    }

    @Test fun aRuleWrittenInObsidianIsShownAsWritten() {
        Fixtures.write(context, "Дом", "- [ ] Отчёт 🔁 every month on the last 📅 2026-11-30\n")
        val activity = edit(TaskRef("- [ ] Отчёт 🔁 every month on the last 📅 2026-11-30", 0)).get()
        assertEquals("Отчёт", fields(activity)[0].text.toString())
        assertTrue(texts(activity).contains("every month on the last"))
        icon(activity, "Изменить повтор").performClick()
        assertTrue(RepeatChoice.entries.none { button(activity, activity.getString(it.button)).isSelected })
    }

    @Test fun aNewTaskIsWrittenWithItsRepeat() {
        val controller = create()
        fields(controller.get())[0].setText("Вынести мусор")
        pickRepeat(controller.get(), "Задать повтор", "Год")
        controller.pause()
        assertTrue(Fixtures.read(context, "Дом").startsWith("# Дом\n- [ ] Вынести мусор 🔁 every year 📅 2026-11-24\n"))
    }

    @Test fun anotherDateIsChosenFromAMonthOpenedOnTheTaskScreen() {
        val activity = edit(milk).get()
        icon(activity, "Изменить срок").performClick()
        assertTrue(icon(activity, "Изменить срок").isSelected)
        assertTrue(texts(activity).contains("Ноябрь 2026"))
        assertEquals(listOf("24"), days(activity).filter { it.isToday }.map { it.text.toString() })
        assertEquals(listOf("25"), days(activity).filter { it.isSelected }.map { it.text.toString() })
        assertPureBlackAndWhite(render(contentRoot(activity)))
        repeat(2) { icon(activity, "Следующий месяц").performClick() }
        days(activity).single { it.contentDescription == "2027-01-05" }.performClick()
        assertTrue("- [ ] Купить молоко 📅 2027-01-05\n" in Fixtures.read(context, "Дом"))
        assertTrue(days(activity).isEmpty())
        assertFalse(icon(activity, "Изменить срок").isSelected)
    }

    @Test fun onlyOnePickerIsOpenAtATime() {
        val activity = edit(milk).get()
        icon(activity, "Изменить срок").performClick()
        icon(activity, "Задать повтор").performClick()
        assertTrue(days(activity).isEmpty())
        assertTrue(button(activity, "Неделя").isShown)
        icon(activity, "Задать повтор").performClick()
        assertTrue(buttons(activity).none { it.text.toString() == "Неделя" })
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun markingATaskDoneReturnsToTheList() {
        val activity = edit(milk).get()
        icon(activity, "Отметить «Купить молоко»").performClick()
        assertTrue("- [x] Купить молоко 📅 2026-11-25 ✅ 2026-11-24\n" in Fixtures.read(context, "Дом"))
        assertTrue(activity.isFinishing)
    }

    @Test fun aNewTaskOffersSaveAndCancel() {
        val activity = create().get()
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(activity))
    }

    @Test fun aTaskOnlyLookedAtOffersDoneAndDeleteUntilItIsEdited() {
        val activity = edit(milk).get()
        val untouched = listOf("Отметить «Купить молоко»", "Действия")
        assertEquals(untouched, pageActions(activity))
        fields(activity)[1].setText("3,2%")
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(activity))
        fields(activity)[1].setText("2,5%")
        assertEquals(untouched, pageActions(activity))
        icon(activity, "Убрать срок").performClick()
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(activity))
    }

    @Test fun cancelInAPickerClosesOnlyThePicker() {
        val activity = edit(milk).get()
        fields(activity)[0].setText("Купить кефир")
        for (picker in listOf("Изменить срок", "Задать повтор", "Задать время")) {
            icon(activity, picker).performClick()
            assertTrue(icon(activity, picker).isSelected, picker)
            icon(activity, "Отмена").performClick()
            assertFalse(icon(activity, picker).isSelected, picker)
            assertFalse(activity.isFinishing, picker)
        }
        assertEquals("Купить кефир", fields(activity)[0].text.toString())
        icon(activity, "Отмена").performClick()
        assertTrue(activity.isFinishing)
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun cancelDropsTheTimeBeingTyped() {
        val controller = edit(milk)
        icon(controller.get(), "Задать время").performClick()
        contentRoot(controller.get()).typeDigits("0930")
        icon(controller.get(), "Отмена").performClick()
        assertEquals(listOf("Отметить «Купить молоко»", "Действия"), pageActions(controller.get()))
        controller.get().finish()
        controller.pause()
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun anOpenPickerOffersSaveAndCancel() {
        val activity = edit(milk).get()
        icon(activity, "Изменить срок").performClick()
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(activity))
        icon(activity, "Изменить срок").performClick()
        assertEquals(listOf("Отметить «Купить молоко»", "Действия"), pageActions(activity))
    }

    @Test fun aNewTaskWrittenBeforeRecreationIsNotWrittenTwiceAndCanBeCancelled() {
        val controller = create()
        fields(controller.get())[0].setText("Вынести мусор")
        controller.recreate()
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(controller.get()))
        fields(controller.get())[0].setText("Вынести старый диван")
        controller.pause()
        assertFalse(Fixtures.read(context, "Дом").contains("Вынести мусор"))
        controller.resume()
        icon(controller.get(), "Отмена").performClick()
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun anEditKeepsSaveAndCancelAfterRecreation() {
        val controller = edit(milk)
        pickDue(controller.get(), "Изменить срок", LocalDate.of(2026, 12, 1))
        controller.recreate()
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(controller.get()))
    }

    @Test fun deletingAsksForASecondTapAndTakesTheSubtasks() {
        val activity = edit(milk).get()
        val delete = action(activity, "Действия", "Удалить")
        delete.performClick()
        assertEquals(home, Fixtures.read(context, "Дом"))
        assertEquals("Удалить?", delete.text.toString())
        letQuestionBeRead()
        delete.performClick()
        assertEquals("# Дом\n- [ ] Полить цветы\n- [x] Позвонить маме ✅ 2026-11-23\n", Fixtures.read(context, "Дом"))
        assertTrue(activity.isFinishing)
    }

    @Test fun aSubtaskIsAddedToItsTask() {
        val activity = edit(milk).get()
        icon(activity, "Добавить подзадачу").performClick()
        val sub = Robolectric.buildActivity(TaskActivity::class.java, shadowOf(activity).nextStartedActivity).setup()
        assertFalse(icon(sub.get(), "Добавить подзадачу").isShown)
        fields(sub.get())[0].setText("Сыр")
        sub.pause()
        assertTrue("\t- [ ] Заодно хлеб\n\t- [ ] Сыр\n- [ ] Полить цветы" in Fixtures.read(context, "Дом"))
    }

    @Test fun moveHandsTheTaskToTheList() {
        val activity = edit(milk).get()
        action(activity, "Действия", "Переместить").performClick()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals(milk.line, started.getStringExtra("move_line"))
        assertTrue(activity.isFinishing)
    }

    @Test fun aTaskCannotMoveWhenTheListIsSortedByDateOrTheTaskIsDone() {
        TaskLists.of(context).setSort("Дом", TaskLists.Sort.DUE)
        assertEquals("Удалить", pageActions(edit(milk).get()).last())
        TaskLists.of(context).setSort("Дом", TaskLists.Sort.MANUAL)
        assertEquals("Удалить", pageActions(edit(TaskRef("- [x] Позвонить маме ✅ 2026-11-23", 0)).get()).last())
    }

    @Test fun aTaskDeletedElsewhereClosesTheScreen() {
        val controller = edit(milk)
        controller.pause().stop()
        Fixtures.write(context, "Дом", "- [ ] Другое\n")
        controller.restart().resume()
        assertTrue(controller.get().isFinishing)
        assertEquals("- [ ] Другое\n", Fixtures.read(context, "Дом"))
    }

    @Test fun aTitleEditedHereKeepsItsTaskFoundForLaterEdits() {
        val controller = edit(milk)
        fields(controller.get())[0].setText("Купить кефир")
        controller.pause().resume()
        pickDue(controller.get(), "Изменить срок", LocalDate.of(2026, 11, 24))
        assertTrue("- [ ] Купить кефир 📅 2026-11-24\n" in Fixtures.read(context, "Дом"))
        assertFalse(controller.get().isFinishing)
    }

    @Test fun aTaskWithoutADueDateOffersNoReminder() {
        val activity = edit(TaskRef("- [ ] Полить цветы", 0)).get()
        assertFalse(icon(activity, "Задать время").isShown)
    }

    @Test fun aTimeSetsAReminderOnTheDueDateAndIsRemoved() {
        val activity = edit(milk).get()
        assertTrue(texts(activity).contains("Без напоминания"))
        assertFalse(icon(activity, "Убрать время").isShown)
        pickTime(activity, "Задать время", LocalTime.of(10, 0))
        assertTrue("- [ ] Купить молоко ⏰ 2026-11-25 10:00 📅 2026-11-25\n" in Fixtures.read(context, "Дом"))
        assertTrue(texts(activity).contains("Напомнить в 10:00"))
        assertTrue(contentRoot(activity).find<DigitField>().isEmpty())
        assertTrue(icon(activity, "Убрать время").isShown)
        assertPureBlackAndWhite(render(contentRoot(activity)))
        icon(activity, "Убрать время").performClick()
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun theTimePickerOpensUnderTheReminderAndATimeTypedThereIsKeptOnLeaving() {
        val controller = edit(milk)
        icon(controller.get(), "Задать время").performClick()
        assertTrue(icon(controller.get(), "Задать время").isSelected)
        assertTrue(texts(controller.get()).contains("09:00"))
        assertPureBlackAndWhite(render(contentRoot(controller.get())))
        contentRoot(controller.get()).typeDigits("0930")
        controller.get().finish()
        controller.pause()
        assertTrue("- [ ] Купить молоко ⏰ 2026-11-25 09:30 📅 2026-11-25\n" in Fixtures.read(context, "Дом"))
    }

    @Test fun aTimeBeingTypedSurvivesRecreation() {
        val controller = edit(milk)
        icon(controller.get(), "Задать время").performClick()
        contentRoot(controller.get()).typeDigits("1645")
        controller.recreate()
        assertTrue(texts(controller.get()).contains("16:45"))
        done(controller.get())
        assertTrue("- [ ] Купить молоко ⏰ 2026-11-25 16:45 📅 2026-11-25\n" in Fixtures.read(context, "Дом"))
    }

    @Test fun aNewTimeKeepsTheReminderOnItsOwnDay() {
        val line = "- [ ] Заплатить ⏰ 2026-11-24 20:00 📅 2026-11-25"
        Fixtures.write(context, "Дом", "$line\n")
        val activity = edit(TaskRef(line, 0)).get()
        assertTrue(texts(activity).contains("Напомнить: Сегодня, 24 нояб., 20:00"))
        pickTime(activity, "Изменить время", LocalTime.of(21, 0))
        assertEquals("- [ ] Заплатить ⏰ 2026-11-24 21:00 📅 2026-11-25\n", Fixtures.read(context, "Дом"))
    }

    @Test fun aTurnedOffRemindersChannelIsSaidUnderTheReminder() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = context.getSystemService(NotificationManager::class.java)
        ReminderNotifications.createChannel(context)
        manager.createNotificationChannel(manager.getNotificationChannel("reminders").apply { importance = NotificationManager.IMPORTANCE_NONE })
        val activity = edit(milk).get()
        pickTime(activity, "Задать время", LocalTime.of(10, 0))
        assertTrue(contentRoot(activity).find<InkTextView>().single { it.text.startsWith("Уведомления выключены") }.isShown)
    }

    @Test fun theFirstReminderAsksForNotifications() {
        val activity = edit(milk).get()
        pickTime(activity, "Задать время", LocalTime.of(10, 0))
        assertEquals(Manifest.permission.POST_NOTIFICATIONS, shadowOf(activity).lastRequestedPermission.requestedPermissions.single())
    }

    @Test fun notificationsTurnedOffAreSaidUnderTheReminderWithAWayToSettings() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        val activity = edit(milk).get()
        val notice = contentRoot(activity).find<InkTextView>().single { it.text.startsWith("Уведомления выключены") }
        assertFalse(notice.isShown)
        pickTime(activity, "Задать время", LocalTime.of(10, 0))
        assertTrue(notice.isShown)
        button(activity, "Открыть настройки").performClick()
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(activity).nextStartedActivity.action)
    }

    @Test fun aNewTaskIsWrittenWithItsReminder() {
        val controller = create()
        fields(controller.get())[0].setText("Вынести мусор")
        pickDue(controller.get(), "Задать срок", LocalDate.of(2026, 11, 25))
        pickTime(controller.get(), "Задать время", LocalTime.of(8, 15))
        controller.pause()
        assertTrue(Fixtures.read(context, "Дом").startsWith("# Дом\n- [ ] Вынести мусор ⏰ 2026-11-25 08:15 📅 2026-11-25\n"))
    }

    @Test fun aLongTitleWrapsAndTheActionKeyStillEndsIt() {
        val line = "- [ ] Согласовать итоговый бюджет проекта на первый квартал с финансовым директором и юристами"
        Fixtures.write(context, "Дом", "$line\n")
        val activity = edit(TaskRef(line, 0)).get()
        render(contentRoot(activity))
        val title = fields(activity)[0]
        assertTrue(title.lineCount > 1, "${title.lineCount} lines")
        assertTrue(title.height >= title.layout.height)
        val info = EditorInfo().also(title::onCreateInputConnection)
        assertEquals(EditorInfo.IME_ACTION_DONE, info.imeOptions and EditorInfo.IME_MASK_ACTION)
        assertEquals(0, info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION)
    }

    @Test fun aDueDateLeavesATaskWithoutSubtasksOnOnePage() {
        context.inkPrefs().edit(commit = true) { putFloat(InkStyle.PREF_TEXT_SIZE_SP, 24f) }
        val flowers = TaskRef("- [ ] Полить цветы", 0)
        val controller = edit(flowers)
        pickDue(controller.get(), "Задать срок", LocalDate.of(2026, 12, 1))
        assertTrue(texts(controller.get()).contains("Без напоминания"))
        repeat(2) { render(contentRoot(controller.get())) }
        assertFalse(icon(controller.get(), "Следующая страница").isShown)
    }

    @Test fun theHeaderNamesWhatTheOpenPickerSets() {
        val activity = edit(milk).get()
        for ((button, name) in listOf("Изменить срок" to "Срок", "Задать повтор" to "Повтор", "Задать время" to "Напоминание")) {
            icon(activity, button).performClick()
            assertEquals(name, texts(activity).first())
        }
        icon(activity, "Задать время").performClick()
        assertTrue(texts(activity).contains("Задача"))
    }

    private fun pickTime(activity: TaskActivity, description: String, time: LocalTime) {
        icon(activity, description).performClick()
        contentRoot(activity).typeDigits("%02d%02d".format(time.hour, time.minute))
        done(activity)
    }

    private fun pickDue(activity: TaskActivity, description: String, date: LocalDate) {
        icon(activity, description).performClick()
        repeat(12) {
            val day = days(activity).singleOrNull { it.contentDescription == date.toString() && it.visibility == View.VISIBLE }
            if (day != null) {
                day.performClick()
                return
            }
            icon(activity, "Следующий месяц").performClick()
        }
        throw AssertionError("$date is not within a year")
    }

    private fun pickRepeat(activity: TaskActivity, description: String, label: String) {
        icon(activity, description).performClick()
        button(activity, label).performClick()
    }

    private fun done(activity: TaskActivity) =
        contentRoot(activity).find<DigitField>().single().onCreateInputConnection(EditorInfo()).performEditorAction(EditorInfo.IME_ACTION_DONE)

    private fun icon(activity: TaskActivity, description: String) = buttons(activity).single { it.contentDescription == description }

    private fun action(activity: TaskActivity, menu: String, label: String): InkButton {
        icon(activity, menu).performClick()
        return shadowOf(context as Application).latestPopupWindow.contentView.find<InkButton>().single { it.text.toString() == label }
    }

    private fun pageActions(activity: TaskActivity) = buttons(activity)
        .filter { it.isShown && generateSequence(it.parent) { parent -> parent.parent }.any { parent -> parent is InkScrollPager } }
        .map { it.contentDescription?.toString() ?: it.text.toString() }
        .filter { it in listOf("Сохранить", "Отмена", "Удалить", "Действия") || "«" in it }

    private fun days(activity: TaskActivity) = contentRoot(activity).find<DayCell>()

    private fun edit(ref: TaskRef): ActivityController<TaskActivity> =
        Robolectric.buildActivity(TaskActivity::class.java, TaskActivity.edit(context, "Дом", ref)).setup()

    private fun create(): ActivityController<TaskActivity> =
        Robolectric.buildActivity(TaskActivity::class.java, TaskActivity.create(context, "Дом")).setup()

    private fun fields(activity: TaskActivity) = contentRoot(activity).find<InkEditText>()

    private fun buttons(activity: TaskActivity) = contentRoot(activity).find<InkButton>()

    private fun button(activity: TaskActivity, label: String) = buttons(activity).single { it.text.toString() == label }

    private fun texts(activity: TaskActivity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }
}
