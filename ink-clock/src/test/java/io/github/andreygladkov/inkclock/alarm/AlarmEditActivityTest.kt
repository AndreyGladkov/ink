package io.github.andreygladkov.inkclock.alarm

import android.app.Application
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Looper
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eraseDigit
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.typeDigits
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkclock.R
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class AlarmEditActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = AlarmStore.of(context)

    @Test fun aNewAlarmIsTypedOnTheKeyboardAndSaved() {
        val activity = open(AlarmEditActivity.create(context))
        assertTrue("07:00" in texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
        contentRoot(activity).typeDigits("645")
        assertTrue("06:45" in texts(activity))
        button(activity, "Пн").performClick()
        button(activity, "Пт").performClick()
        contentRoot(activity).find<InkEditText>().single().setText("Спортзал")
        save(activity)
        assertEquals(Alarm(1, 6, 45, setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), "Спортзал"), store.get(1))
        assertTrue(activity.isFinishing)
    }

    @Test fun theDoubleZeroKeyTypesAWholeHour() {
        val activity = open(AlarmEditActivity.create(context))
        contentRoot(activity).typeDigits("600")
        assertTrue("06:00" in texts(activity), "${texts(activity)}")
    }

    @Test fun anImpossibleTimeIsNotSaved() {
        val activity = open(AlarmEditActivity.create(context))
        contentRoot(activity).typeDigits("975")
        save(activity)
        assertTrue(contentRoot(activity).find<InkTextView>().single { it.text.toString() == "Такого времени нет" }.isShown)
        assertFalse(activity.isFinishing)
        save(activity)
        assertTrue(activity.isFinishing)
        assertNull(store.get(1))
    }

    @Test fun aNewAlarmLeftUntouchedIsNotMade() {
        val activity = open(AlarmEditActivity.create(context))
        save(activity)
        assertTrue(activity.isFinishing)
        assertNull(store.get(1))
    }

    @Test fun anAlarmAskedForByAnotherAppIsMadeAsShown() {
        val activity = open(requested(hour = 6, minute = 30, label = "Поезд"))
        save(activity)
        assertEquals(Alarm(1, 6, 30, label = "Поезд"), store.get(1))
    }

    @Test fun anAlarmAskedForByAnotherAppKeepsItsDaysSoundAndVibration() {
        val activity = open(requested(hour = 6, minute = 30, days = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), ringtone = Ringtone.Silent, vibrates = false))
        assertTrue(button(activity, "Пн").isSelected)
        assertTrue("Без звука" in texts(activity))
        save(activity)
        assertEquals(Alarm(1, 6, 30, setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), ringtone = Ringtone.Silent, vibrates = false), store.get(1))
    }

    @Test fun anAlarmAskedForWithoutATimeOpensAtSevenWithItsLabel() {
        val activity = open(requested(label = "Поезд"))
        assertTrue("07:00" in texts(activity))
        assertEquals("Поезд", contentRoot(activity).find<InkEditText>().single().text.toString())
    }

    @Test fun editsSurviveRecreation() {
        store.save(Alarm(5, 7, 30, isEnabled = false))
        val controller = Robolectric.buildActivity(AlarmEditActivity::class.java, AlarmEditActivity.edit(context, 5)).setup()
        contentRoot(controller.get()).typeDigits("645")
        button(controller.get(), "Пн").performClick()
        contentRoot(controller.get()).find<InkEditText>().single().setText("Спортзал")
        icon(controller.get(), "Изменить сигнал").performClick()
        val picker = shadowOf(controller.get()).nextStartedActivityForResult
        shadowOf(controller.get()).receiveResult(picker.intent, android.app.Activity.RESULT_OK,
            Intent().putExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, null as Uri?))
        controller.recreate()
        val activity = controller.get()
        assertTrue("06:45" in texts(activity), "${texts(activity)}")
        assertTrue("Без звука" in texts(activity))
        save(activity)
        assertEquals(Alarm(5, 6, 45, setOf(DayOfWeek.MONDAY), "Спортзал", ringtone = Ringtone.Silent), store.get(5))
    }

    @Test fun anAlarmAskedForByAnotherAppCanBeDeclined() {
        val activity = open(requested(hour = 6, minute = 30, label = "Поезд"))
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(activity))
        icon(activity, "Отмена").performClick()
        assertTrue(activity.isFinishing)
        assertNull(store.get(1))
    }


    @Test fun aNewAlarmOffersSaveAndCancel() {
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(open(AlarmEditActivity.create(context))))
    }

    @Test fun aNewAlarmOpensTheKeyboardForItsTime() {
        val controller = Robolectric.buildActivity(AlarmEditActivity::class.java, AlarmEditActivity.create(context)).setup()
        val keyboard = shadowOf(controller.get().getSystemService(InputMethodManager::class.java))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(keyboard.isSoftInputVisible)
        controller.windowFocusChanged(true)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(keyboard.isSoftInputVisible)
    }

    @Test fun anUntouchedAlarmIsSwitchedInPlace() {
        store.save(Alarm(5, 7, 30, label = "Подъём"))
        val activity = open(AlarmEditActivity.edit(context, 5))
        assertEquals(listOf("Будильник на 07:30", "Удалить"), pageActions(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
        icon(activity, "Будильник на 07:30").performClick()
        assertFalse(store.get(5)!!.isEnabled)
        assertFalse(activity.isFinishing)
        assertEquals(R.drawable.ic_alarm_off, icon(activity, "Будильник на 07:30").icon)
        assertEquals(listOf("Будильник на 07:30", "Удалить"), pageActions(activity))
        icon(activity, "Будильник на 07:30").performClick()
        assertTrue(store.get(5)!!.isEnabled)
    }

    @Test fun anyEditOffersSaveAndCancelUntilItIsUndone() {
        store.save(Alarm(5, 7, 30, label = "Подъём"))
        val activity = open(AlarmEditActivity.edit(context, 5))
        val untouched = pageActions(activity)
        button(activity, "Пн").performClick()
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(activity))
        button(activity, "Пн").performClick()
        assertEquals(untouched, pageActions(activity))
        contentRoot(activity).find<InkEditText>().single().setText("Спортзал")
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(activity))
        contentRoot(activity).find<InkEditText>().single().setText("Подъём")
        assertEquals(untouched, pageActions(activity))
        contentRoot(activity).typeDigits("815")
        assertEquals(listOf("Сохранить", "Отмена"), pageActions(activity))
    }

    @Test fun aLongLabelIsShownWhole() {
        store.save(Alarm(5, 7, 30, label = "Выпить таблетки, покормить кота, полить цветы и выйти из дома"))
        val activity = open(AlarmEditActivity.edit(context, 5))
        render(contentRoot(activity))
        assertTrue(contentRoot(activity).find<InkEditText>().single().lineCount > 1)
    }


    @Test fun anAlarmOnlyLookedAtStaysOff() {
        store.save(Alarm(5, 7, 30, isEnabled = false))
        val activity = open(AlarmEditActivity.edit(context, 5))
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertTrue(activity.isFinishing)
        assertEquals(Alarm(5, 7, 30, isEnabled = false), store.get(5))
    }

    @Test fun editingKeepsTheAlarmAndCanEraseDigits() {
        store.save(Alarm(5, 7, 30, label = "Подъём", isEnabled = false))
        val activity = open(AlarmEditActivity.edit(context, 5))
        assertTrue("07:30" in texts(activity))
        contentRoot(activity).typeDigits("815")
        contentRoot(activity).eraseDigit()
        contentRoot(activity).typeDigits("0")
        save(activity)
        assertEquals(Alarm(5, 8, 10, label = "Подъём"), store.get(5))
    }

    @Test fun cancelLeavesTheAlarmAsItWas() {
        store.save(Alarm(5, 7, 30, label = "Подъём", isEnabled = false))
        val activity = open(AlarmEditActivity.edit(context, 5))
        contentRoot(activity).typeDigits("815")
        contentRoot(activity).find<InkButton>().single { it.contentDescription == "Отмена" }.performClick()
        assertTrue(activity.isFinishing)
        assertEquals(Alarm(5, 7, 30, label = "Подъём", isEnabled = false), store.get(5))
    }

    @Test fun theChosenRingtoneIsKept() {
        val activity = open(AlarmEditActivity.create(context))
        icon(activity, "Изменить сигнал").performClick()
        val picker = shadowOf(activity).nextStartedActivityForResult
        assertEquals(RingtoneManager.ACTION_RINGTONE_PICKER, picker.intent.action)
        shadowOf(activity).receiveResult(picker.intent, android.app.Activity.RESULT_OK,
            Intent().putExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, null as Uri?))
        assertTrue("Без звука" in texts(activity))
        save(activity)
        assertEquals(Ringtone.Silent, store.get(1)!!.ringtone)
    }

    @Test fun deletingAsksFirst() {
        store.save(Alarm(5, 7, 30))
        val activity = open(AlarmEditActivity.edit(context, 5))
        render(contentRoot(activity))
        icon(activity, "Удалить").performClick()
        assertEquals(Alarm(5, 7, 30), store.get(5))
        val block = shadowOf(context as Application).latestPopupWindow.contentView as ViewGroup
        assertEquals("Точно удалить?", (block.getChildAt(0) as InkButton).text.toString())
        block.getChildAt(0).performClick()
        assertNull(store.get(5))
        assertTrue(activity.isFinishing)
    }


    private fun requested(
        hour: Int? = null,
        minute: Int = 0,
        label: String? = null,
        days: Set<DayOfWeek> = emptySet(),
        ringtone: Ringtone = Ringtone.Default,
        vibrates: Boolean = true,
    ) = AlarmEditActivity.request(context, AlarmRequest(hour, minute, label, days, vibrates, ringtone, skipUi = false))

    private fun open(intent: Intent) = Robolectric.buildActivity(AlarmEditActivity::class.java, intent).setup().get()

    @Test fun theWeekIsOneBlockOfJoinedDays() {
        val activity = open(AlarmEditActivity.create(context))
        val days = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").map { button(activity, it) }
        render(contentRoot(activity))
        assertTrue(!days.first().isJoinedStart && days.first().isJoinedEnd && days.last().isJoinedStart && !days.last().isJoinedEnd)
        assertTrue(days.drop(1).dropLast(1).all { it.isJoinedStart && it.isJoinedEnd })
        assertTrue(days.zipWithNext().all { (a, b) -> b.left < a.right }, "${days.map { it.left to it.right }}")
    }

    private fun save(activity: AlarmEditActivity) = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Сохранить" }.performClick()

    private fun icon(activity: AlarmEditActivity, description: String) = contentRoot(activity).find<InkButton>().single { it.contentDescription == description }

    private fun pageActions(activity: AlarmEditActivity) = contentRoot(activity).find<InkButton>()
        .filter { it.isShown && it.contentDescription != null && it.contentDescription != "Изменить сигнал" && it.text.isEmpty() && "страниц" !in it.contentDescription }
        .map { it.contentDescription.toString() }

    private fun button(activity: AlarmEditActivity, label: String) = contentRoot(activity).find<InkButton>().first { it.text.toString() == label }

    private fun texts(activity: AlarmEditActivity) = contentRoot(activity).find<InkTextView>().map { it.text.toString() }
}
