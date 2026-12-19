package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.A9_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InkToggleRowTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun aTapAnywhereOnTheRowFlipsTheSwitchAndSaysSo() {
        val changes = mutableListOf<Boolean>()
        val row = InkToggleRow(context, "Подписи вкладок", checked = false) { changes += it }
        assertEquals("Выкл", row.stateDescription)
        row.performClick()
        assertTrue(row.isChecked)
        assertEquals("Вкл", row.stateDescription)
        row.performClick()
        assertFalse(row.isChecked)
        assertEquals(listOf(true, false), changes)
    }

    @Test fun theSwitchFillsWhenOnAndStaysPureBlackAndWhite() {
        val row = InkToggleRow(context, "Подписи вкладок", checked = false) {}.apply { setBackgroundColor(Color.WHITE) }
        val off = render(row, A9_WIDTH, 200)
        assertPureBlackAndWhite(off)
        row.isChecked = true
        val on = render(row, A9_WIDTH, 200)
        assertPureBlackAndWhite(on)
        val black = { bitmap: Bitmap -> (0 until bitmap.width).sumOf { x -> (0 until bitmap.height).count { y -> bitmap.getPixel(x, y) == Color.BLACK } } }
        assertTrue(black(on) > black(off))
    }
}
