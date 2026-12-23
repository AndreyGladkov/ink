package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class MonthGridTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val november = YearMonth.of(2026, 11)
    private val today = LocalDate.of(2026, 11, 24)

    @Test fun sixWeeksFromMondayWithTheDaysOfOtherMonthsHidden() {
        val grid = MonthGrid(context).apply { show(november, today, null) }
        assertEquals(MonthGrid.WEEKS * MonthGrid.DAYS_IN_WEEK, grid.days.size)
        assertEquals("пн", grid.find<InkTextView>().first { it !is DayCell }.text.toString().lowercase())
        assertEquals(View.INVISIBLE, grid.days.first().visibility)
        assertEquals("2026-11-01", grid.days[6].contentDescription)
    }

    @Test fun weeksStartWhereTheLanguagesLikelyCountryStartsThem() {
        assertEquals(DayOfWeek.MONDAY, MonthGrid.firstDayOfWeek(Locale.forLanguageTag("ru")))
        assertEquals(DayOfWeek.SUNDAY, MonthGrid.firstDayOfWeek(Locale.forLanguageTag("en-US")))
        assertEquals("Ноябрь 2026", MonthGrid.title(november, Locale.forLanguageTag("ru")))
    }

    @Test fun weekendsAndTheirNamesAreBold() {
        val grid = MonthGrid(context).apply { show(november, today, null) }
        val names = grid.find<InkTextView>().filter { it !is DayCell }
        assertEquals(listOf(false, false, false, false, false, true, true), names.map { it.isBold })
        assertEquals(listOf(false, false, false, false, false, true, true), grid.days.take(MonthGrid.DAYS_IN_WEEK).map { it.isBold })
        assertTrue(MonthGrid.isWeekend(DayOfWeek.SUNDAY, Locale.forLanguageTag("en-US")))
        assertTrue(!MonthGrid.isWeekend(DayOfWeek.FRIDAY, Locale.forLanguageTag("ru")))
    }

    @Test fun todayIsFilledTheSelectedDayRingedAndMarkedDaysDotted() {
        val grid = MonthGrid(context).apply {
            show(november, today, LocalDate.of(2026, 11, 26), mapOf(LocalDate.of(2026, 11, 26) to 1))
            setBackgroundColor(Color.WHITE)
        }
        val picture = render(grid, height = 1200)
        assertPureBlackAndWhite(picture)
        val todayCell = cell(grid, "2026-11-24")
        val selected = cell(grid, "2026-11-26")
        val plain = cell(grid, "2026-11-25")
        assertEquals(Color.BLACK, aboveTheNumber(picture, todayCell).last())
        assertEquals(Color.WHITE, aboveTheNumber(picture, selected).last())
        assertTrue(Color.BLACK in aboveTheNumber(picture, selected))
        assertTrue(Color.BLACK !in aboveTheNumber(picture, plain))
        assertEquals(1, dots(picture, selected))
        assertEquals(0, dots(picture, plain))
    }

    @Test fun aDayGetsADotForEachThingOnItUpToThree() {
        val counts = (1..5).associate { LocalDate.of(2026, 11, it) to it }
        val grid = MonthGrid(context).apply {
            show(november, today, null, counts)
            setBackgroundColor(Color.WHITE)
        }
        val picture = render(grid, height = 1200)
        assertPureBlackAndWhite(picture)
        assertEquals(listOf(1, 2, 3, 3, 3), (1..5).map { dots(picture, cell(grid, "2026-11-0$it")) })
        assertEquals(0, dots(picture, cell(grid, "2026-11-06")))
    }

    @Test fun aCompactMonthLeavesOutOnlyAWeekItDoesNotReach() {
        val grid = MonthGrid(context).apply { isCompact = true }
        fun weeks(month: YearMonth) = grid.apply { show(month, today, null) }.days.count { (it.parent as View).visibility == View.VISIBLE } / MonthGrid.DAYS_IN_WEEK
        assertEquals(listOf(6, 5, 5), listOf(november, YearMonth.of(2026, 12), YearMonth.of(2027, 2)).map(::weeks))
        assertEquals(5, grid.weeks)
        grid.isCompact = false
        assertEquals(6, weeks(YearMonth.of(2026, 12)))
    }

    @Test fun atItsShortestTheMonthKeepsDotsApartFromTheRing() {
        val day = LocalDate.of(2026, 11, 26)
        val grid = MonthGrid(context).apply {
            show(november, today, day, mapOf(day to 3))
            setBackgroundColor(Color.WHITE)
        }
        render(grid, height = 1200)
        val picture = render(grid, height = grid.shortestHeight)
        assertPureBlackAndWhite(picture)
        val cell = cell(grid, "2026-11-26")
        val (x, y) = origin(cell)
        val column = (y until y + cell.height).map { picture.getPixel(x + cell.width / 2, it) == Color.BLACK }
        assertEquals(1, column.takeLast(1 + (5 * context.resources.displayMetrics.density).toInt()).let { listOf(false) + it }.zipWithNext().count { (before, here) -> !before && here })
        assertTrue(!column.first() && Color.BLACK in aboveTheNumber(picture, cell))
    }

    @Test fun squeezedDotsStayClearOfTheNextWeeksCircle() {
        val above = LocalDate.of(2026, 11, 19)
        val grid = MonthGrid(context).apply {
            show(november, LocalDate.of(2026, 11, 26), null, mapOf(above to 3))
            setBackgroundColor(Color.WHITE)
        }
        render(grid, height = 1200)
        for (extra in 0..8) {
            val picture = render(grid, height = grid.shortestHeight + extra * MonthGrid.WEEKS)
            val cell = cell(grid, "2026-11-19")
            val (x, y) = origin(cell)
            val column = (y until y + 2 * cell.height).map { picture.getPixel(x + cell.width / 2, it) == Color.BLACK }
            val dotEnd = (0 until cell.height).last { column[it] }
            val clear = column.drop(dotEnd + 1).takeWhile { !it }.size
            assertTrue(clear >= (2 * context.resources.displayMetrics.density).toInt() - 1, "$clear px between the dots and the circle, $extra px over the shortest")
        }
    }

    @Test fun aTapReportsItsDate() {
        var tapped: LocalDate? = null
        val grid = MonthGrid(context).apply {
            show(november, today, null)
            onDay = { tapped = it }
        }
        cell(grid, "2026-11-30").performClick()
        assertEquals(LocalDate.of(2026, 11, 30), tapped)
    }

    private fun cell(grid: MonthGrid, date: String) = grid.days.single { it.contentDescription == date }

    private fun origin(cell: View): IntArray {
        var x = 0
        var y = 0
        var view: View? = cell
        while (view != null && view !is MonthGrid) {
            x += view.left
            y += view.top
            view = view.parent as? View
        }
        return intArrayOf(x, y)
    }

    private fun aboveTheNumber(picture: Bitmap, cell: DayCell): List<Int> {
        val (x, y) = origin(cell)
        val numberTop = y + cell.height / 2 - (cell.textSize * 0.4f).toInt()
        return (y until numberTop).map { picture.getPixel(x + cell.width / 2, it) }
    }

    private fun dots(picture: Bitmap, cell: DayCell): Int {
        val (x, y) = origin(cell)
        val belowTheCircle = y + cell.height / 2 + (cell.textSize * 0.95f).toInt()
        return (belowTheCircle until y + cell.height).maxOf { row ->
            val dark = (x until x + cell.width).map { picture.getPixel(it, row) == Color.BLACK }
            (listOf(false) + dark).zipWithNext().count { (before, here) -> !before && here }
        }
    }
}
