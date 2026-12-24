package io.github.andreygladkov.ink.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SMALL_QUALIFIERS)
class TitleFitTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun <T : InkTextView> T.measured(widthPx: Int) = apply {
        layoutParams = ViewGroup.LayoutParams(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
        measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
    }

    private fun InkTextView.lines() = text.toString().let { all -> (0 until lineCount).map { all.substring(layout.getLineStart(it), layout.getLineEnd(it)).trim() } }

    @Test fun aLongNameIsCutToItsLinesAndKeepsTheCountAndTheDetailUnderIt() {
        val row = InkTitledButton(context, "Константин Константинопольский-Преображенский из отдела закупок", 2, " (3)") { title, _ -> twoLines(title, "пропущ.") }
            .measured(300)
        assertEquals(3, row.lineCount, row.text.toString())
        assertTrue(row.lines()[1].endsWith("… (3)"), row.text.toString())
        assertEquals("пропущ.", row.lines()[2])
    }

    @Test fun aWordWiderThanTheRowStartsOnItsOwnLine() {
        val title = InkTitleView(context, 2).apply { title = "Анна Константинопольская-Преображенская" }.measured(200)
        assertEquals("Анна", title.lines().first())
        assertEquals(2, title.lineCount)
        assertTrue(title.text.endsWith("…"), title.text.toString())
    }

    @Test fun aWordWiderThanTheRowIsBrokenAfterItsHyphens() {
        val title = InkTitleView(context, 3).apply { title = "Петропавловск-Камчатский" }.measured(220)
        assertEquals(listOf("Петропавловск-", "Камчатский"), title.lines())
        assertEquals("Петропавловск-Камчатский", title.measured(460).text.toString())
    }

    @Test fun aShortNameStaysAsItIs() {
        val title = InkTitleView(context, 2).apply { title = "Мама" }.measured(300)
        assertEquals("Мама", title.text.toString())
        title.title = "Папа"
        assertEquals("Папа", title.measured(300).text.toString())
    }

    @Test fun aOneLineTitleFillsItsLineAndKeepsTheSuffix() {
        val view = InkTitleView(context, 1).apply {
            title = "Константин Константинопольский-Задунайский"
            suffix = " (3)"
        }.measured(300)
        assertEquals(1, view.lineCount)
        assertTrue(Regex("Константин К.+… \\(3\\)").matches(view.text), view.text.toString())
    }

    @Test fun aWordIsNeverContinuedOnTheNextLineAtAnyWidth() {
        for (width in 200..460 step 4) {
            val lines = InkTitleView(context, 2).apply { title = "Константин Константинопольский-Задунайский Старший" }.measured(width).lines()
            assertTrue(lines.size <= 2 && lines.first() in setOf("Константин", "Константин Константинопольский-"), "$width: $lines")
        }
    }

    @Test fun aOneLineTitleIsNeverBlankAtAnyWidthAndSize() {
        for (scale in listOf(1f, 1.3f, 2f)) for (width in 150..460) {
            val view = InkTitleView(context, 1).apply {
                textScale = scale
                title = "Стоматологическая клиника «Белый клык» на Тверской"
                suffix = " (12)"
            }.measured(width)
            assertTrue(view.lineCount == 1 && view.text.endsWith(" (12)") && !view.text.startsWith("\n"), "$scale, $width: ${view.text}")
        }
    }

    @Test fun theShortTitleStandsInOnlyWhenTheTitleWouldBeCut() {
        val view = InkTitleView(context, 2).apply {
            title = "Анна Иванова, Константин Константинопольский"
            shortTitle = "Анна, Константин"
        }
        assertEquals("Анна, Константин", view.measured(250).text.toString())
        assertEquals("Анна Иванова, Константин Константинопольский", view.measured(460).text.toString().replace('\n', ' '))
    }
}
