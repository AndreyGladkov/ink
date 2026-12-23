package io.github.andreygladkov.inkclock.timer

import android.app.Application
import android.graphics.Insets
import android.graphics.Rect
import android.os.Looper
import android.text.Layout
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.typeDigits
import io.github.andreygladkov.ink.ui.DigitField
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkButtonRow
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.inkclock.MainActivity
import io.github.andreygladkov.inkclock.R
import io.github.andreygladkov.inkclock.Tab
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class TimerScreenTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = TimerStore.of(context)

    @Test fun aTimerIsTypedStartedPausedAndResetInBlackAndWhite() {
        val activity = open()
        assertTrue("00ч 00м 00с" in texts(activity), "${texts(activity)}")
        contentRoot(activity).typeDigits("500")
        assertTrue("00ч 05м 00с" in texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        button(activity, "Старт").performClick()
        assertIs<Timer.Running>(store.timer())
        assertTrue("05:00" in texts(activity) && texts(activity).any { it.startsWith("до ") }, "${texts(activity)}")
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Новый будильник" })
        assertPureBlackAndWhite(render(contentRoot(activity)))

        button(activity, "Пауза").performClick()
        assertTrue("на паузе" in texts(activity))
        button(activity, "+1 мин").performClick()
        assertEquals(360_000, (store.timer() as Timer.Paused).durationMs)
        button(activity, "Сброс").performClick()
        assertEquals(Timer.Idle, store.timer())
        assertTrue(button(activity, "5 мин").isShown)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(shadowOf(activity.getSystemService(InputMethodManager::class.java)).isSoftInputVisible)
    }

    @Test fun theNumberPadOpensOnlyOnATapOnTheTimerAndItsDoneKeyStartsIt() {
        val activity = open()
        shadowOf(Looper.getMainLooper()).idle()
        val keyboard = shadowOf(activity.getSystemService(InputMethodManager::class.java))
        assertFalse(keyboard.isSoftInputVisible)
        render(contentRoot(activity))
        val field = contentRoot(activity).find<DigitField>().single()
        assertTrue(field.width < (field.parent as View).width)
        field.requestFocus()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(keyboard.isSoftInputVisible)
        val connection = field.onCreateInputConnection(EditorInfo())
        connection.commitText("130", 1)
        connection.performEditorAction(EditorInfo.IME_ACTION_DONE)
        assertEquals(90_000, (store.timer() as Timer.Running).durationMs)
        assertFalse(keyboard.isSoftInputVisible)
    }

    @Test fun theKeyboardCoversTheTabsAndLiftsOnlyTheTimerAboveIt() {
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val tabs = root.find<InkTabBar<Tab>>().single()
        val tabsTop = Rect().also { tabs.getDrawingRect(it); root.offsetDescendantRectToMyCoords(tabs, it) }.top
        root.dispatchApplyWindowInsets(WindowInsets.Builder().setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, KEYBOARD_PX))
            .setVisible(WindowInsets.Type.ime(), true).build())
        render(root)
        assertEquals(tabsTop, Rect().also { tabs.getDrawingRect(it); root.offsetDescendantRectToMyCoords(tabs, it) }.top)
        val field = root.find<DigitField>().single()
        val bounds = Rect().also { field.getDrawingRect(it); root.offsetDescendantRectToMyCoords(field, it) }
        assertTrue(bounds.bottom <= root.height - KEYBOARD_PX, "${bounds.bottom}")
    }

    @Test fun recentDurationsAreBorderlessAndDividedAndStartAtOnce() {
        listOf(5_000L, 55_000L, 60_000L, 90_000L).forEach(store::remember)
        val activity = open()
        val recent = listOf("1 мин 30 с", "1 мин", "55 с", "5 с").map { button(activity, it) }
        assertTrue(recent.none { it.isBordered })
        val row = recent.first().parent as InkButtonRow
        assertEquals(LinearLayout.SHOW_DIVIDER_MIDDLE, row.showDividers)
        assertEquals(recent, (0 until row.childCount).map(row::getChildAt))
        assertPureBlackAndWhite(render(contentRoot(activity)))
        recent.first().performClick()
        assertEquals(90_000, (store.timer() as Timer.Running).durationMs)
    }

    @Test fun aLongRecentDurationIsLeftOutRatherThanShrinkingTheRow() {
        listOf(35_999_000L, 45_000L, 5_400_000L, 1_500_000L).forEach(store::remember)
        val activity = open()
        render(contentRoot(activity))
        assertTrue(button(activity, "25 мин").textScale >= 0.7f)
        assertTrue("9 ч 59 мин 59 с" !in texts(activity), "${texts(activity)}")
    }

    @Test fun theBiggestTextStillFitsTheTypedTime() {
        context.inkPrefs().edit(commit = true) { putFloat(InkStyle.PREF_TEXT_SIZE_SP, 24f) }
        val activity = open()
        render(contentRoot(activity))
        val field = contentRoot(activity).find<DigitField>().single()
        assertTrue(Layout.getDesiredWidth(field.text, field.paint) <= field.width - field.paddingLeft - field.paddingRight)
    }

    @Test fun presetsAreAlwaysShownBelowTheRecentDurations() {
        val fresh = open()
        val presets = listOf("10 мин", "30 мин", "1 ч").map { button(fresh, it) }
        val presetRow = presets.first().parent as InkButtonRow
        assertEquals(presets, (0 until presetRow.childCount).map(presetRow::getChildAt))
        presets.last().performClick()
        assertEquals(3_600_000, (store.timer() as Timer.Running).durationMs)
        TimerActions.reset(context)

        store.remember(90_000L)
        val activity = open()
        assertPureBlackAndWhite(render(contentRoot(activity)))
        val recent = button(activity, "1 мин 30 с")
        val ten = button(activity, "10 мин")
        assertTrue(recent.parent !== ten.parent)
        val recentTop = IntArray(2).also(recent::getLocationInWindow)[1]
        val tenTop = IntArray(2).also(ten::getLocationInWindow)[1]
        assertTrue(recentTop < tenTop, "recent at $recentTop, presets at $tenTop")
    }

    @Test fun resetTakesTheDeskClockPlaceAtTheEndOfThePageRowWhileATimerIsSet() {
        TimerActions.start(context, 300_000)
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val reset = button(activity, "Сброс")
        assertEquals(root.width, IntArray(2).also(reset::getLocationInWindow)[0] + reset.width)
        assertTrue(root.find<InkButton>().none { it.isShown && it.text.toString() == "Сброс" })
        val deskClock = root.find<InkButton>().single { it.contentDescription == context.getString(R.string.desk_clock) && it.parent === reset.parent }
        assertFalse(deskClock.isShown)
        val addMinute = button(activity, "+1 мин")
        assertTrue(addMinute.width < root.width / 2, "${addMinute.width} of ${root.width}")
        reset.performClick()
        assertEquals(Timer.Idle, store.timer())
        assertFalse(reset.isShown)
        assertTrue(deskClock.isShown)
    }

    @Test fun aLabelledTimerShowsItsLabel() {
        TimerActions.start(context, 300_000, label = "Чай")
        val activity = open()
        assertTrue(texts(activity).any { it.startsWith("Чай · до ") }, "${texts(activity)}")
        button(activity, "Пауза").performClick()
        assertTrue("Чай · на паузе" in texts(activity))
    }

    @Test fun pauseAndResumeTakeTheMainActionSlotOfThePageRow() {
        TimerActions.start(context, 300_000)
        val activity = open()
        render(contentRoot(activity))
        val action = primaryAction(activity)
        assertEquals("Пауза", action.contentDescription)
        assertEquals(0, IntArray(2).also(action::getLocationInWindow)[0])
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.text.toString() in setOf("Пауза", "Продолжить") })
        action.performClick()
        assertIs<Timer.Paused>(store.timer())
        assertEquals("Продолжить", action.contentDescription)
        action.performClick()
        assertIs<Timer.Running>(store.timer())
        assertEquals("Пауза", action.contentDescription)
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun startIsTheMainActionOfThePageRowAndTheTimeSitsWhereTheStopwatchShowsItsTime() {
        val activity = open()
        val root = contentRoot(activity)
        val entryTop = IntArray(2).also(root.find<DigitField>().single()::getLocationInWindow)[1]
        contentRoot(activity).typeDigits("500")
        render(root)
        val start = button(activity, "Старт")
        val settings = button(activity, "Настройки")
        assertEquals(0, IntArray(2).also(start::getLocationInWindow)[0])
        val settingsTop = IntArray(2).also(settings::getLocationInWindow)[1]
        val startTop = IntArray(2).also(start::getLocationInWindow)[1]
        assertTrue(settingsTop < startTop + start.height && startTop < settingsTop + settings.height, "start at $startTop, settings at $settingsTop")
        assertTrue(root.find<InkButton>().none { it.isShown && it.text.toString() == "Старт" })
        start.performClick()
        render(root)
        assertEquals("Пауза", start.contentDescription)
        val remaining = root.find<InkTextView>().single { it.isShown && it.text.toString() == "05:00" }
        assertEquals(entryTop, IntArray(2).also(remaining::getLocationInWindow)[1])
    }

    @Test fun startShowsOnlyWhileATimeIsTypedAndKeepsItsSlot() {
        val activity = open()
        val start = primaryAction(activity)
        assertEquals(View.INVISIBLE, start.visibility)
        contentRoot(activity).typeDigits("5")
        assertEquals(View.VISIBLE, start.visibility)
        contentRoot(activity).find<DigitField>().single().onKeyDown(KeyEvent.KEYCODE_DEL, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
        assertEquals(View.INVISIBLE, start.visibility)
        assertEquals(Timer.Idle, store.timer())
    }

    private fun open() = Robolectric.buildActivity(MainActivity::class.java, MainActivity.intent(context, Tab.TIMER)).setup().windowFocusChanged(true).get()

    private fun button(activity: MainActivity, label: String) =
        contentRoot(activity).find<InkButton>().filter { it.isShown }.first { it.text.toString() == label || it.contentDescription == label }

    private fun primaryAction(activity: MainActivity) =
        contentRoot(activity).find<InkButton>().single { it.contentDescription in setOf("Старт", "Пауза", "Продолжить") }

    private fun texts(activity: MainActivity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private companion object {
        const val KEYBOARD_PX = 700
    }
}
