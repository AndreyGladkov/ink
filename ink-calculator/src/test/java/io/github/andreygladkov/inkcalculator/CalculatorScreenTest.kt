package io.github.andreygladkov.inkcalculator

import android.app.Application
import android.content.ClipboardManager
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkcalculator.calc.CalculatorStore
import io.github.andreygladkov.inkcalculator.calc.Entry
import io.github.andreygladkov.inkcalculator.calc.TapeLine
import io.github.andreygladkov.inkcalculator.settings.SettingsActivity
import io.github.andreygladkov.inkcalculator.ui.FitTextView
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class CalculatorScreenTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = CalculatorStore.of(context)

    @Test fun aSumIsPreviewedThenMovesToTheTapeInBlackAndWhite() {
        val activity = open()
        assertEquals("0", expression(activity).text.toString())
        press(activity, "1", "2", "+", "3", "0", ",", "5")
        assertEquals("12 + 30,5", expression(activity).text.toString())
        assertEquals("= 42,5", preview(activity).text.toString())
        assertPureBlackAndWhite(render(contentRoot(activity)))

        press(activity, "=")
        assertEquals("42,5", expression(activity).text.toString())
        assertEquals("", preview(activity).text.toString())
        assertEquals(listOf("12 + 30,5 = 42,5"), tape(activity).map { it.text.toString() })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun onASmallScreenHistoryStaysOverTheKeysAndEveryKeyRowAboveTheSettings() {
        (1..5).forEach { store.remember(TapeLine("$it+$it", "${it * 2}")) }
        val activity = open()
        val root = contentRoot(activity)
        render(root, SMALL_WIDTH, SMALL_HEIGHT)
        fun top(view: View) = IntArray(2).also(view::getLocationInWindow)[1]
        val equals = key(activity, "=")
        val settings = root.find<InkButton>().single { it.contentDescription == "Настройки" }
        assertTrue(top(equals) + equals.height <= top(settings), "= ends at ${top(equals) + equals.height}, settings start at ${top(settings)}")
        val lines = root.find<InkPagedList>().single()
        assertTrue(lines.height >= 36 * root.resources.displayMetrics.density, "${lines.height} px of history")
        assertPureBlackAndWhite(render(root, SMALL_WIDTH, SMALL_HEIGHT))
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun theKeysKeepTheirPlaceWhateverIsTyped() {
        InkStyle.TEXT_SIZES_SP.forEach { size ->
            context.inkPrefs().edit().putFloat(InkStyle.PREF_TEXT_SIZE_SP, size).commit()
            store.entry = Entry()
            val activity = open()
            val root = contentRoot(activity)
            fun places(): List<List<Int>> {
                render(root, SMALL_WIDTH, SMALL_HEIGHT)
                return listOf("C", "7", "1", "=").map { label -> key(activity, label).let { listOf(IntArray(2).also(it::getLocationInWindow)[1], it.height) } }
            }
            val empty = places()
            press(activity, "5", "÷", "0", "=")
            assertEquals(empty, places(), "with an error at $size")
            press(activity, "C")
            repeat(6) { press(activity, *"1234567".map(Char::toString).toTypedArray(), "+") }
            press(activity, "9")
            assertEquals(empty, places(), "with a long expression at $size")
            assertTrue(expression(activity).text.endsWith("1\u00A0234\u00A0567 + 9"), "${expression(activity).text} at $size")
            assertTrue(expression(activity).text.matches(Regex("(…?\\d.*)")), "${expression(activity).text} at $size")
            press(activity, "=")
            assertEquals(empty, places(), "with a result at $size")
            val equals = key(activity, "=")
            val settings = root.find<InkButton>().single { it.contentDescription == "Настройки" }
            assertTrue(IntArray(2).also(equals::getLocationInWindow)[1] + equals.height <= IntArray(2).also(settings::getLocationInWindow)[1], "= is cut at $size")
        }
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun aLineOfHistoryIsShownWholeOrNotAtAll() {
        (1..5).forEach { store.remember(TapeLine("$it+$it", "${it * 2}")) }
        InkStyle.TEXT_SIZES_SP.forEach { size ->
            context.inkPrefs().edit().putFloat(InkStyle.PREF_TEXT_SIZE_SP, size).commit()
            store.entry = Entry()
            val activity = open()
            val root = contentRoot(activity)
            val history = root.find<InkPagedList>().single()
            val line = 36 * root.resources.displayMetrics.density
            press(activity, "4", "5", "0", "0", "÷", "1", "2")
            render(root, SMALL_WIDTH, SMALL_HEIGHT)
            assertEquals(View.VISIBLE, history.visibility, "at $size")
            assertTrue(history.height >= line, "${history.height} px of history at $size")
            repeat(6) { press(activity, "+", *"1234567".map(Char::toString).toTypedArray()) }
            render(root, SMALL_WIDTH, SMALL_HEIGHT)
            assertEquals(history.height >= line, history.visibility == View.VISIBLE, "${history.height} px of history at $size")
        }
    }

    @Test fun anOperatorTypedLastEndsAtTheEdge() {
        val activity = open()
        press(activity, "2", "5", "0", "×")
        assertEquals("250 ×", expression(activity).text.toString())
    }

    @Test fun theEqualsKeyIsFilled() {
        assertTrue(key(open(), "=").isSelected)
    }

    @Test fun divisionByZeroIsSaidAndKeepsTheExpression() {
        val activity = open()
        press(activity, "5", "÷", "0", "=")
        assertEquals("5 ÷ 0", expression(activity).text.toString())
        assertEquals("Делить на ноль нельзя", preview(activity).text.toString())
        press(activity, "C")
        assertEquals("0", expression(activity).text.toString())
        assertEquals("", preview(activity).text.toString())
    }

    @Test fun aTapeLineGivesItsResultToTheExpression() {
        store.remember(TapeLine("40+2", "42"))
        val activity = open()
        press(activity, "2", "×")
        tape(activity).single().performClick()
        assertEquals("2 × 42", expression(activity).text.toString())
        assertEquals("= 84", preview(activity).text.toString())
    }

    @Test fun theTapeShowsTheLatestLinesAboveTheKeypadAndThePageRowTurnsToOlderOnes() {
        (1..20).forEach { store.remember(TapeLine("$it+$it", "${it * 2}")) }
        val activity = open()
        val shown = tape(activity)
        assertTrue(shown.isNotEmpty() && shown.size < 20, "${shown.size} lines shown")
        assertEquals("20 + 20 = 40", shown.last().text.toString())
        contentRoot(activity).find<InkButton>().single { it.contentDescription == "Предыдущая страница" }.performClick()
        val older = tape(activity)
        assertEquals("${20 - shown.size} + ${20 - shown.size} = ${(20 - shown.size) * 2}", older.last().text.toString())
    }

    @Test fun theEntrySurvivesTheActivity() {
        press(open(), "7", "×", "6")
        val again = open()
        assertEquals("7 × 6", expression(again).text.toString())
        assertEquals("= 42", preview(again).text.toString())
    }

    @Test fun aLongNumberShrinksToOneLine() {
        val activity = open()
        val text = expression(activity)
        render(contentRoot(activity))
        val big = text.textScale
        press(activity, *"123456789012345".map(Char::toString).toTypedArray())
        render(contentRoot(activity))
        assertTrue(text.textScale < big, "${text.textScale}")
        assertEquals(1, text.lineCount)
    }

    @Test fun aLongResultShrinksTheOneLinePreviewAndAShortOneGrowsItBack() {
        context.inkPrefs().edit().putFloat(InkStyle.PREF_TEXT_SIZE_SP, InkStyle.TEXT_SIZES_SP.max()).commit()
        val activity = open()
        render(contentRoot(activity))
        val line = preview(activity)
        press(activity, "1", "÷", "7", "0", "0", "0", "0", "0", "0", "0")
        render(contentRoot(activity))
        assertEquals("= 1,42857142857143e−8", line.text.toString())
        assertFits(line)
        val small = line.textScale
        press(activity, "C", "2", "+", "2")
        render(contentRoot(activity))
        assertTrue(line.textScale > small, "${line.textScale} after $small")
    }

    @Test fun theExpressionGrowsBackAfterClear() {
        val activity = open()
        render(contentRoot(activity))
        val text = expression(activity)
        val big = text.textScale
        press(activity, *"123456789012345".map(Char::toString).toTypedArray())
        render(contentRoot(activity))
        press(activity, "C")
        render(contentRoot(activity))
        assertEquals(big, text.textScale)
    }

    @Test fun keysFitTheirLabelsAtTheLargestTextSize() {
        context.inkPrefs().edit().putFloat(InkStyle.PREF_TEXT_SIZE_SP, InkStyle.TEXT_SIZES_SP.max()).commit()
        val activity = open()
        render(contentRoot(activity))
        listOf("=", "+", "÷", "7").map { key(activity, it) }.forEach { key ->
            assertTrue(key.height >= key.paddingTop + key.layout.height + key.paddingBottom, "'${key.text}' is cut: ${key.height} px")
        }
    }

    @Test fun aLongPressCopiesTheValueUngroupedWithAPlainMinus() {
        val activity = open()
        press(activity, "1", "2", "3", "4", "−", "5", "0", "0", "0")
        expression(activity).performLongClick()
        assertEquals("-3766", context.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString())
    }

    @Test fun settingsSitUnderThePageNumberOfAPageRowUnderTheKeypad() {
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val settings = root.find<InkButton>().single { it.contentDescription == "Настройки" }
        val keypadBottom = root.find<InkButton>().filter { it.text.toString() == "=" }.maxOf { IntArray(2).also(it::getLocationInWindow)[1] + it.height }
        assertTrue(IntArray(2).also(settings::getLocationInWindow)[1] >= keypadBottom)
        settings.performClick()
        assertEquals(SettingsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun sharedLookSettingsChangedWhileAwayRebuildTheScreenOnReturn() {
        listOf(InkPagedList.PREF_NUMBER_ICON, InkPagedList.PREF_SCROLL).forEach { key ->
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            val shown = controller.get()
            controller.pause().stop()
            val prefs = context.inkPrefs()
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, key == InkPagedList.PREF_NUMBER_ICON)).commit()
            controller.restart().start().resume()
            shadowOf(Looper.getMainLooper()).idle()
            assertNotSame(shown, controller.get(), key)
        }
    }

    private fun assertFits(view: InkTextView) {
        val available = view.width - view.paddingLeft - view.paddingRight
        assertTrue(view.paint.measureText(view.text.toString()) <= available, "'${view.text}' overflows $available px")
    }

    private fun open() = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun press(activity: MainActivity, vararg labels: String) = labels.forEach { key(activity, it).performClick() }

    private fun key(activity: MainActivity, label: String) = contentRoot(activity).find<InkButton>()
        .first { it.text.toString() == label }

    private fun fitted(activity: MainActivity) = contentRoot(activity).find<FitTextView>()

    private fun expression(activity: MainActivity) = fitted(activity)[0]

    private fun preview(activity: MainActivity) = fitted(activity)[1]

    private fun tape(activity: MainActivity): List<InkTextView> {
        render(contentRoot(activity))
        shadowOf(Looper.getMainLooper()).idle()
        return contentRoot(activity).find<InkPagedList>().single().find<InkButton>().filter { it.visibility == View.VISIBLE }
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun aLongSumOfOneDigitNumbersKeepsTheKeysInPlaceAndShowsItsEnd() {
        val activity = open()
        val root = contentRoot(activity)
        fun place(): Int {
            render(root, SMALL_WIDTH, SMALL_HEIGHT)
            return IntArray(2).also(key(activity, "=")::getLocationInWindow)[1]
        }
        val empty = place()
        repeat(29) { press(activity, "1", "+") }
        press(activity, "9")
        assertEquals(empty, place())
        assertTrue(expression(activity).text.matches(Regex("…1 \\+ .*1 \\+ 9")), expression(activity).text.toString())
    }

    @Test fun inHalfOfTheScreenTheLastKeyRowStaysAboveThePageRow() {
        val activity = open()
        val root = contentRoot(activity)
        val density = root.resources.displayMetrics.density
        for (heightDp in listOf(350, 380, 420)) {
            render(root, height = (heightDp * density).toInt())
            fun top(view: View) = IntArray(2).also(view::getLocationInWindow)[1]
            val equals = key(activity, "=")
            val settings = root.find<InkButton>().single { it.contentDescription == "Настройки" }
            assertTrue(top(equals) + equals.height <= top(settings), "at $heightDp dp = ends at ${top(equals) + equals.height}, settings start at ${top(settings)}")
        }
    }
}
