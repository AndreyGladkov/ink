package io.github.andreygladkov.inkclock

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.openTab
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.selectedTab
import io.github.andreygladkov.ink.tabLabels
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkclock.alarm.Alarm
import io.github.andreygladkov.inkclock.alarm.AlarmActions
import io.github.andreygladkov.inkclock.alarm.AlarmEditActivity
import io.github.andreygladkov.inkclock.alarm.AlarmStore
import io.github.andreygladkov.inkclock.desk.DeskClockActivity
import io.github.andreygladkov.inkclock.pomodoro.PomodoroStore
import io.github.andreygladkov.inkclock.ring.RingActivity
import io.github.andreygladkov.inkclock.ring.RingService
import io.github.andreygladkov.inkclock.settings.SettingsActivity
import io.github.andreygladkov.inkclock.timer.Timer
import io.github.andreygladkov.inkclock.timer.TimerStore
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class MainActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = AlarmStore.of(context)
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    @Test fun listsAlarmsByTimeWithTheNextOneInBlackAndWhite() {
        store.save(Alarm(1, 9, 0, isEnabled = false))
        store.save(Alarm(2, 6, 30, days = DayOfWeek.entries.toSet(), label = "Работа"))
        val activity = open()
        val texts = texts(activity)
        assertTrue(texts.indexOf("06:30") in 0 until texts.indexOf("09:00"), "$texts")
        assertTrue("Каждый день · Работа" in texts)
        assertTrue(texts.any { it.startsWith("Следующий: ") && "06:30" in it }, "$texts")
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun openingSetsAgainTheAlarmAForceStopErased() {
        store.save(Alarm(1, 6, 30, days = DayOfWeek.entries.toSet()))
        assertNull(alarmManager.nextAlarmClock)
        open()
        assertEquals(store.get(1)!!.nextRing(ZonedDateTime.now())!!.toInstant().toEpochMilli(), alarmManager.nextAlarmClock?.triggerTime)
    }

    @Test fun openingSetsAgainTheTimerAndThePomodoroAForceStopErased() {
        val timer = Timer.start(300_000, System.currentTimeMillis())
        TimerStore.of(context).save(timer)
        val pomodoros = PomodoroStore.of(context)
        val pomodoro = pomodoros.pomodoro().start(System.currentTimeMillis())
        pomodoros.save(pomodoro)
        open()
        assertEquals(setOf(timer.endsAt, pomodoro.endsAt(pomodoros.plan())), shadowOf(alarmManager).scheduledAlarms.map { it.triggerAtMs }.toSet())
    }

    @Test fun newAlarmDeskClockAndSettingsSitInThePageRowUnderTheTabs() {
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val shown = listOf("Новый будильник", "Настройки", "Настольные часы").map { name ->
            root.find<InkButton>().single { it.isShown && it.contentDescription == name }
        }
        val left = shown.map { IntArray(2).also(it::getLocationInWindow)[0] }
        assertEquals(left.sorted(), left)
        val tabs = root.find<InkTabBar<Tab>>().single()
        assertTrue(shown.all { IntArray(2).also(it::getLocationInWindow)[1] > IntArray(2).also(tabs::getLocationInWindow)[1] })
        shown[1].performClick()
        assertEquals(SettingsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun newAlarmShowsOnlyOnTheAlarmsTab() {
        val activity = open()
        val tabs = contentRoot(activity).find<InkTabBar<Tab>>().single()
        tabs.select(Tab.TIMER)
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Новый будильник" })
        assertTrue(contentRoot(activity).find<InkButton>().single { it.isShown && it.contentDescription == "Настольные часы" }.isShown)
        tabs.select(Tab.ALARMS)
        contentRoot(activity).find<InkButton>().single { it.isShown && it.contentDescription == "Новый будильник" }.performClick()
        assertEquals(AlarmEditActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Suppress("DEPRECATION")
    @Test fun backReturnsToTheTabTheAppOpenedOnBeforeClosing() {
        val activity = open()
        val tabs = contentRoot(activity).find<InkTabBar<Tab>>().single()
        tabs.select(Tab.STOPWATCH)
        activity.onBackPressed()
        assertEquals(Tab.ALARMS, tabs.selected)
        assertFalse(activity.isFinishing)
        activity.onBackPressed()
        assertTrue(activity.isFinishing)
    }

    @Test fun withoutAlarmsSaysSoOnce() {
        val texts = texts(open())
        assertTrue("Будильников нет" in texts)
        assertFalse("Все будильники выключены" in texts)
    }

    @Test fun withEveryAlarmOffSaysSo() {
        store.save(Alarm(1, 7, 0, isEnabled = false))
        assertTrue("Все будильники выключены" in texts(open()))
    }

    @Test fun theToggleIconTurnsAnAlarmOnAndOff() {
        store.save(Alarm(1, 7, 0))
        val activity = open()
        toggle(activity).performClick()
        assertFalse(store.get(1)!!.isEnabled)
        assertEquals(R.drawable.ic_alarm_off, toggle(activity).icon)
        assertEquals("Выкл", toggle(activity).stateDescription)
        toggle(activity).performClick()
        assertTrue(store.get(1)!!.isEnabled)
        assertEquals(R.drawable.ic_alarm_on, toggle(activity).icon)
        assertEquals("Вкл", toggle(activity).stateDescription)
    }

    @Test fun theBinDeletesAnAlarmOnASecondTap() {
        store.save(Alarm(1, 7, 0, days = DayOfWeek.entries.toSet(), label = "Работа"))
        store.save(Alarm(2, 9, 0))
        val activity = open()
        bin(activity).performClick()
        assertEquals(2, store.all().size)
        assertFalse(toggle(activity).isShown)
        assertTrue("Точно удалить?" in texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
        bin(activity).performClick()
        assertEquals(listOf(2), store.all().map { it.id })
        assertTrue("07:00" !in texts(activity))
    }

    @Test fun tappingAnAlarmOpensItsEditor() {
        store.save(Alarm(1, 7, 0))
        val activity = open()
        (toggle(activity).parent as android.view.View).performClick()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(AlarmEditActivity::class.java.name, started.component?.className)
        assertEquals(1, started.getIntExtra("alarm_id", -1))
    }

    @Test fun aRingWhileTheAppIsOpenShowsTheRingScreen() {
        AlarmActions.save(context, Alarm(1, 7, 0))
        val activity = open()
        val service = Robolectric.buildService(RingService::class.java, Intent(context, RingService::class.java).putExtra(RingService.EXTRA_ALARM_ID, 1))
            .create().startCommand(0, 1)
        assertEquals(RingActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertNull(shadowOf(service.get()).lastForegroundNotification.fullScreenIntent)
        service.destroy()
    }

    @Test fun theClockButtonOpensTheDeskClock() {
        val activity = open()
        contentRoot(activity).find<InkButton>().single { it.isShown && it.contentDescription == "Настольные часы" }.performClick()
        assertEquals(DeskClockActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    private fun open() = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun toggle(activity: MainActivity) = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Будильник на 07:00" }

    private fun bin(activity: MainActivity) = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Удалить будильник на 07:00" }

    private fun texts(activity: MainActivity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    @Test fun aLookChangedInAnotherAppRebuildsTheScreenOnReturnOnTheSameTab() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val shown = controller.get()
        val other = tabLabels(shown).last()
        openTab(shown, other)
        controller.pause().stop()
        context.inkPrefs().edit(commit = true) { putBoolean(InkStyle.PREF_INVERTED, true) }
        controller.restart().start().resume()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotSame(shown, controller.get())
        assertEquals(other, selectedTab(controller.get()))
    }
}
