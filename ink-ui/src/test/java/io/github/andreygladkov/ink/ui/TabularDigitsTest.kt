package io.github.andreygladkov.ink.ui

import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TabularDigitsTest {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT
        fontFeatureSettings = "pnum"
        textSize = 100f
    }

    @Test fun digitsOfDifferentWidthsTakeTheSameRoom() {
        assertNotEquals(paint.measureText("1"), paint.measureText("0"), "the test font must have proportional digits")
        assertEquals(colonPosition("11:11.11"), colonPosition("00:00.00"))
        assertEquals(width("11:11.11"), width("00:00.00"))
    }

    @Test fun everyDigitAndOnlyDigitsAreCovered() {
        val text = TabularDigits.apply("Круг 12 · 03:04") as Spanned
        val covered = text.indices.filter { text.getSpans(it, it + 1, Any::class.java).isNotEmpty() }
        assertEquals(text.indices.filter { text[it].isDigit() }, covered)
    }

    @Test fun textWithoutDigitsIsLeftAsItIs() {
        val text = "Пауза"
        assertSame(text, TabularDigits.apply(text))
    }

    private fun layout(text: String) = StaticLayout.Builder.obtain(TabularDigits.apply(text), 0, text.length, paint, 10_000)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()

    private fun colonPosition(text: String) = layout(text).getPrimaryHorizontal(text.indexOf(':'))

    private fun width(text: String) = layout(text).getLineWidth(0)
}
