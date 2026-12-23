package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.graphics.Rect
import android.os.Bundle
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.typeDigits
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PickersActivity : Activity() {
    var date: LocalDate? = LocalDate.of(2026, 11, 25)
    var time: LocalTime = LocalTime.of(7, 45)
    var size: String? = "M"
    var city: String? = "Рим"
    val chosen = mutableListOf<Any>()
    lateinit var pickers: InlinePickers

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pickers = InlinePickers(this, 8)
        val dateButton = InkButton(this).apply { text = "Дата" }
        val timeButton = InkButton(this).apply { text = "Время" }
        val sizeButton = InkButton(this).apply { text = "Размер" }
        val cityButton = InkButton(this).apply { text = "Город" }
        InkWindow.setContent(this, ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(LinearLayout(this@PickersActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(View(this@PickersActivity), LinearLayout.LayoutParams(1, resources.displayMetrics.heightPixels / 2))
            addView(dateButton)
            addView(pickers.date("date", dateButton, { date }, { LocalDate.of(2026, 11, 24) }) {
                date = it
                chosen += it
            })
            addView(timeButton)
            addView(pickers.time("time", timeButton, { time }) {
                time = it
                chosen += it
            })
            addView(sizeButton)
            addView(pickers.options("size", sizeButton, listOf("S" to "Малый", "M" to "Средний", "L" to "Большой"), 2, { size }) {
                size = it
                chosen += it
            })
            addView(cityButton)
            addView(pickers.list("city", cityButton, listOf("Рим", "Осло", "Лима").map { it to it }, { city }) {
                city = it
                chosen += it
            })
            addView(View(this@PickersActivity), LinearLayout.LayoutParams(1, resources.displayMetrics.heightPixels))
        }) })
        pickers.restore(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pickers.save(outState)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InlinePickersTest {
    @Test fun aTimeOpensUnderItsButtonWithTheNumberPadAndTypedDigitsReplaceIt() {
        val activity = open()
        tap(activity, "Время")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(button(activity, "Время").isSelected)
        assertTrue(shadowOf(activity.getSystemService(InputMethodManager::class.java)).isSoftInputVisible)
        assertTrue(texts(activity).contains("07:45"))
        contentRoot(activity).typeDigits("1830")
        assertTrue(texts(activity).contains("18:30"))
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun theDoneKeyTakesTheTimeAndClosesThePicker() {
        val activity = open()
        tap(activity, "Время")
        val info = EditorInfo()
        val connection = contentRoot(activity).find<DigitField>().single().onCreateInputConnection(info)
        assertEquals(InputType.TYPE_CLASS_NUMBER, info.inputType)
        connection.commitText("815", 1)
        connection.performEditorAction(EditorInfo.IME_ACTION_DONE)
        assertEquals(listOf<Any>(LocalTime.of(8, 15)), activity.chosen)
        assertTrue(contentRoot(activity).find<DigitField>().isEmpty())
        assertFalse(button(activity, "Время").isSelected)
    }

    @Test fun tappingTheButtonAgainTakesTheTimeAndUntouchedChoosesNothing() {
        val activity = open()
        tap(activity, "Время")
        tap(activity, "Время")
        assertTrue(activity.chosen.isEmpty())
        tap(activity, "Время")
        contentRoot(activity).typeDigits("930")
        tap(activity, "Время")
        assertEquals(listOf<Any>(LocalTime.of(9, 30)), activity.chosen)
    }

    @Test fun anImpossibleTimeIsNotTakenButItsButtonDropsIt() {
        val activity = open()
        tap(activity, "Время")
        contentRoot(activity).typeDigits("999")
        assertFalse(activity.pickers.take())
        assertTrue(contentRoot(activity).find<InkTextView>().single { it.text.toString() == "Такого времени нет" }.isShown)
        tap(activity, "Дата")
        assertTrue(days(activity).isEmpty())
        tap(activity, "Время")
        assertTrue(contentRoot(activity).find<DigitField>().isEmpty())
        assertTrue(activity.chosen.isEmpty())
    }

    @Test fun openingAnotherPickerTakesTheTimeTypedSoFar() {
        val activity = open()
        tap(activity, "Время")
        contentRoot(activity).typeDigits("1015")
        tap(activity, "Дата")
        assertEquals(listOf<Any>(LocalTime.of(10, 15)), activity.chosen)
        assertTrue(button(activity, "Дата").isSelected)
        assertFalse(button(activity, "Время").isSelected)
    }

    @Test fun aTypedTimeSurvivesRecreation() {
        val controller = Robolectric.buildActivity(PickersActivity::class.java).setup()
        tap(controller.get(), "Время")
        contentRoot(controller.get()).typeDigits("815")
        controller.recreate()
        assertTrue(texts(controller.get()).contains("08:15"))
        assertTrue(controller.get().pickers.take())
        assertEquals(listOf<Any>(LocalTime.of(8, 15)), controller.get().chosen)
    }

    @Test fun theMonthOfTheDateIsShownWithTheDateSelectedAndTodayFilled() {
        val activity = open()
        tap(activity, "Дата")
        assertTrue(texts(activity).contains("Ноябрь 2026"))
        val shown = days(activity).filter { it.visibility == View.VISIBLE }
        assertEquals((1..30).map(Int::toString), shown.map { it.text.toString() })
        assertEquals(listOf("25"), shown.filter { it.isSelected }.map { it.text.toString() })
        assertEquals(listOf("24"), shown.filter { it.isToday }.map { it.text.toString() })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun withoutADateTodaysMonthOpensWithNothingSelected() {
        val activity = open()
        activity.date = null
        tap(activity, "Дата")
        assertTrue(texts(activity).contains("Ноябрь 2026"))
        assertTrue(days(activity).none { it.isSelected })
    }

    @Test fun arrowsChangeTheMonthAndATapTakesTheDayAndClosesThePicker() {
        val activity = open()
        tap(activity, "Дата")
        nextMonth(activity)
        assertTrue(texts(activity).contains("Декабрь 2026"))
        assertTrue(days(activity).none { it.isToday && it.visibility == View.VISIBLE })
        days(activity).single { it.contentDescription == "2026-12-31" }.performClick()
        assertEquals(listOf<Any>(LocalDate.of(2026, 12, 31)), activity.chosen)
        assertTrue(days(activity).isEmpty())
        assertFalse(button(activity, "Дата").isSelected)
    }

    @Test fun anOpenedPickerIsScrolledFullyIntoView() {
        val activity = open()
        val scroll = contentRoot(activity).find<ScrollView>().single()
        assertEquals(0, scroll.scrollY)
        tap(activity, "Дата")
        shadowOf(Looper.getMainLooper()).idle()
        val grid = contentRoot(activity).find<MonthGrid>().single()
        val bottom = IntArray(2).also(grid::getLocationOnScreen)[1] + grid.height
        val visible = Rect().also(scroll::getGlobalVisibleRect)
        assertTrue(scroll.scrollY > 0)
        assertTrue(bottom <= visible.bottom, "grid ends at $bottom, the screen at ${visible.bottom}")
        assertTrue(IntArray(2).also(button(activity, "Дата")::getLocationOnScreen)[1] >= visible.top)
    }

    @Test fun aTimeStaysInViewWhenTheKeyboardTakesItsRoom() {
        val activity = open()
        val scroll = contentRoot(activity).find<ScrollView>().single()
        tap(activity, "Время")
        shadowOf(Looper.getMainLooper()).idle()
        scroll.layoutParams = scroll.layoutParams.apply { height = 400 }
        shadowOf(Looper.getMainLooper()).idle()
        val shown = Rect()
        val time = contentRoot(activity).find<DigitField>().single()
        assertEquals(400, scroll.height)
        assertTrue(time.getGlobalVisibleRect(shown) && shown.height() == time.height, "$shown of ${time.height}")
    }

    @Test fun theShownMonthSurvivesRecreation() {
        val controller = Robolectric.buildActivity(PickersActivity::class.java).setup()
        tap(controller.get(), "Дата")
        nextMonth(controller.get())
        controller.recreate()
        assertTrue(texts(controller.get()).contains("Декабрь 2026"))
    }

    @Test fun optionsOpenUnderTheirButtonWithTheCurrentOneSelectedAndATapTakesOne() {
        val activity = open()
        assertTrue(contentRoot(activity).find<InkButton>().none { it.text.toString() == "Средний" })
        tap(activity, "Размер")
        assertTrue(button(activity, "Размер").isSelected)
        assertEquals(listOf("Средний"), contentRoot(activity).find<InkButton>().filter { it.isSelected && it.text.toString() != "Размер" }.map { it.text.toString() })
        assertEquals(listOf(2, 1), contentRoot(activity).find<InkButtonRow>().map { it.childCount })
        assertPureBlackAndWhite(render(contentRoot(activity)))
        tap(activity, "Большой")
        assertEquals(listOf<Any>("L"), activity.chosen)
        assertTrue(contentRoot(activity).find<InkButton>().none { it.text.toString() == "Большой" })
        assertFalse(button(activity, "Размер").isSelected)
    }

    @Test fun aListOpensOneOptionToALineWithoutFramesAndTheCurrentOneInBold() {
        val activity = open()
        tap(activity, "Город")
        val rows = listOf("Рим", "Осло", "Лима").map { button(activity, it) }
        assertEquals(listOf(true, false, false), rows.map { it.isBold })
        assertTrue(rows.none { it.isBordered || it.isSelected })
        assertEquals(1, rows.map { it.parent }.distinct().size)
        assertPureBlackAndWhite(render(contentRoot(activity)))
        tap(activity, "Лима")
        assertEquals(listOf<Any>("Лима"), activity.chosen)
        assertTrue(contentRoot(activity).find<InkButton>().none { it.text.toString() == "Осло" })
        assertFalse(button(activity, "Город").isSelected)
    }

    @Test fun tappingTheOptionsButtonAgainClosesThemWithoutAChoice() {
        val activity = open()
        tap(activity, "Размер")
        tap(activity, "Размер")
        assertTrue(contentRoot(activity).find<InkButton>().none { it.text.toString() == "Средний" })
        assertTrue(activity.chosen.isEmpty())
    }

    private fun open() = Robolectric.buildActivity(PickersActivity::class.java).setup().windowFocusChanged(true).get()

    private fun button(activity: Activity, label: String) = contentRoot(activity).find<InkButton>().single { it.text.toString() == label }

    private fun tap(activity: Activity, label: String) = button(activity, label).performClick()

    private fun nextMonth(activity: Activity) = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Следующий месяц" }.performClick()

    private fun days(activity: Activity) = contentRoot(activity).find<DayCell>()

    private fun texts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }
}
