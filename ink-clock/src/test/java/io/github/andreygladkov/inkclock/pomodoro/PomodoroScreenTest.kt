package io.github.andreygladkov.inkclock.pomodoro

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkclock.MainActivity
import io.github.andreygladkov.inkclock.R
import io.github.andreygladkov.inkclock.Tab
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class PomodoroScreenTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = PomodoroStore.of(context)

    @Test fun workStartsKeepsTheScreenOnAndStopsInBlackAndWhite() {
        val activity = open()
        assertTrue(listOf("Работа", "25 мин", "Сегодня 0 из 8 · до длинного перерыва 4").all { it in texts(activity) }, "${texts(activity)}")
        assertEquals(PomodoroDial(25, black = 25, refills = false), dial(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        button(activity, "Начать работу").performClick()
        assertTrue(store.pomodoro().isRunning)
        assertTrue(texts(activity).any { it.startsWith("осталось 25 мин · до ") }, "${texts(activity)}")
        assertEquals(25, dial(activity).black)
        assertTrue(keepsScreenOn(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        button(activity, "Стоп").performClick()
        assertFalse(store.pomodoro().isRunning)
        assertFalse(keepsScreenOn(activity))
    }

    @Test fun aWaitingBreakShowsTheCycleAndTheDayAndCanBeSkipped() {
        store.save(Pomodoro(Phase.LONG_BREAK, cycleDone = 4, doneToday = 9, day = PomodoroActions.today()))
        val activity = open()
        assertTrue(listOf("Длинный перерыв", "15 мин", "Сегодня 9 из 8").all { it in texts(activity) }, "${texts(activity)}")
        assertEquals(PomodoroDial(15, black = 0, refills = true), dial(activity))
        val root = contentRoot(activity)
        assertPureBlackAndWhite(render(root))
        val skip = button(activity, "Пропустить")
        assertEquals(root.width, IntArray(2).also(skip::getLocationInWindow)[0] + skip.width)
        assertTrue(root.find<InkButton>().none { it.isShown && it.text.toString() == "Пропустить" })
        val deskClock = root.find<InkButton>().single { it.contentDescription == context.getString(R.string.desk_clock) && it.parent === skip.parent }
        assertFalse(deskClock.isShown)
        skip.performClick()
        assertEquals(Pomodoro(Phase.WORK, cycleDone = 0, doneToday = 9, day = PomodoroActions.today()), store.pomodoro())
        assertTrue(texts(activity).contains("Сегодня 9 из 8 · до длинного перерыва 4"), "${texts(activity)}")
        assertFalse(skip.isShown)
        assertTrue(deskClock.isShown)
    }

    @Test fun theDayRowIsCentredUnderTheTomato() {
        store.save(Pomodoro(cycleDone = 1, doneToday = 1, day = PomodoroActions.today()))
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val icons = tomatoIcons(activity)
        assertEquals(8, icons.size)
        val left = IntArray(2).also(icons.first()::getLocationInWindow)[0]
        val right = root.width - IntArray(2).also(icons.last()::getLocationInWindow)[0] - icons.last().width
        assertTrue(abs(left - right) <= 1, "left margin $left, right margin $right")
        assertTrue("Сегодня 1 из 8 · до длинного перерыва 3" in texts(activity), "${texts(activity)}")
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun elevenTomatoesFitASmallScreen() {
        store.save(Pomodoro(doneToday = 11, day = PomodoroActions.today()))
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val icons = tomatoIcons(activity)
        assertEquals(11, icons.size)
        assertTrue(IntArray(2).also(icons.first()::getLocationInWindow)[0] >= 0)
        assertTrue(IntArray(2).also(icons.last()::getLocationInWindow)[0] + icons.last().width <= root.width)
    }

    @Test fun aPhaseThatRanOutWhileAwayIsFinishedWhenShown() {
        store.save(Pomodoro().start(now = Instant.now().toEpochMilli() - 26 * 60_000L))
        val activity = open()
        assertEquals(Phase.SHORT_BREAK, store.pomodoro().phase)
        assertTrue(button(activity, "Начать перерыв").isShown)
    }

    @Test fun startAndStopSitAtTheStartOfThePageRowBesideTheSettings() {
        val activity = open()
        render(contentRoot(activity))
        val start = button(activity, "Начать работу")
        val settings = button(activity, "Настройки")
        assertEquals(0, IntArray(2).also(start::getLocationInWindow)[0])
        val settingsTop = IntArray(2).also(settings::getLocationInWindow)[1]
        val startTop = IntArray(2).also(start::getLocationInWindow)[1]
        assertTrue(settingsTop < startTop + start.height && startTop < settingsTop + settings.height, "start at $startTop, settings at $settingsTop")
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.text.toString() == "Начать работу" })
        start.performClick()
        assertEquals("Стоп", start.contentDescription)
        assertTrue(start.isShown)
    }

    @Test fun theScreenStaysOnOnlyWhenTheSettingAllows() {
        store.keepsScreenOn = false
        val activity = open()
        button(activity, "Начать работу").performClick()
        assertFalse(keepsScreenOn(activity))
    }

    private fun open() = Robolectric.buildActivity(MainActivity::class.java, MainActivity.intent(context, Tab.POMODORO)).setup().get()

    @Test fun aWindowTooNarrowForTheTomatoesStillShowsThem() {
        store.save(Pomodoro(doneToday = 11, day = PomodoroActions.today()))
        val activity = open()
        val screen = contentRoot(activity).find<PomodoroScreen>().single()
        val narrow = screen.paddingLeft + screen.paddingRight + ROOM_PX
        screen.measure(View.MeasureSpec.makeMeasureSpec(narrow, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.EXACTLY))
        screen.layout(0, 0, narrow, screen.height)
        shadowOf(Looper.getMainLooper()).idle()
        val icons = screen.find<ImageView>()
        assertEquals(11, icons.size)
        assertTrue(icons.all { it.drawable.intrinsicWidth >= 1 })
    }

    private fun tomatoIcons(activity: MainActivity) = contentRoot(activity).find<ImageView>().filter { it.isShown }

    private fun dial(activity: MainActivity) = contentRoot(activity).find<TomatoView>().single().dial!!

    private fun keepsScreenOn(activity: MainActivity) = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0

    private fun button(activity: MainActivity, label: String) =
        contentRoot(activity).find<InkButton>().first { it.isShown && (it.text.toString() == label || it.contentDescription == label) }

    private fun texts(activity: MainActivity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private companion object {
        const val ROOM_PX = 20
    }
}
