package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkPixels
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.render
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InkButtonTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After fun pixelsOff() {
        InkPixels.face = null
    }

    @Test fun inThePixelLookSelectedIconsSitOnEqualSquaresWhateverTheirCellWidth() {
        InkPixels.face = Typeface.DEFAULT
        val density = context.resources.displayMetrics.density
        val side = ((24 + 2 * 8) * density).roundToInt()
        listOf(150, 200).forEach { width ->
            val button = iconButton(context, R.drawable.ic_arrow_back, "back").apply { isSelected = true }
            val bitmap = render(button, width = width, height = 150)
            val row = (0 until width).filter { bitmap.getPixel(it, 75) == Color.BLACK }
            assertEquals(side, row.last() - row.first() + 1, "width $width")
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(width / 2, 75 - side / 2 - 3))
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(width / 2 - side / 2 - 3, 75))
        }
    }

    @Test fun aSelectedTabWithALabelStillFillsItsCell() {
        InkPixels.face = Typeface.DEFAULT
        val bitmap = render(pressed { isBordered = false; icon = R.drawable.ic_arrow_back; text = "Tab" }, width = 300, height = 150)
        assertEquals(Color.BLACK, bitmap.getPixel(0, 0))
    }

    @Test fun pressedBorderedButtonKeepsItsRoundedCorners() {
        val bitmap = render(pressed { isBordered = true }, width = 300, height = 150)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
        assertEquals(Color.BLACK, bitmap.getPixel(150, 2))
    }

    @Test fun pressedBorderlessButtonFillsItsCellSquare() {
        val bitmap = render(pressed { isBordered = false }, width = 300, height = 150)
        assertEquals(Color.BLACK, bitmap.getPixel(0, 0))
    }

    @Test fun borderlessButtonCanRoundItsFill() {
        val bitmap = render(pressed { isBordered = false; isFillRounded = true }, width = 300, height = 150)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
        assertEquals(Color.BLACK, bitmap.getPixel(150, 2))
    }

    @Test fun aJoinedSideKeepsSquareCorners() {
        val bitmap = render(pressed { isJoinedEnd = true }, width = 300, height = 150)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
        assertEquals(Color.BLACK, bitmap.getPixel(299, 0))
        assertEquals(Color.BLACK, bitmap.getPixel(299, 149))
    }

    @Test fun twoInvertedJoinedNeighboursKeepALineBetweenThem() {
        val border = (InkStyle.LINE_DP * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        val first = InkButton(context).apply { isBordered = true; isJoinedEnd = true; isSelected = true }
        val second = InkButton(context).apply { isBordered = true; isJoinedStart = true }
        val row = InkButtonRow(context, -border, 1f).apply { addButton(first); addButton(second) }
        val one = render(row, width = 600, height = 150)
        val lineEnd = (0 until 599).first { one.getPixel(it, 75) == Color.BLACK && one.getPixel(it + 1, 75) == Color.WHITE }

        second.isSelected = true
        val both = render(row, width = 600, height = 150)
        assertEquals(Color.WHITE, both.getPixel(lineEnd, 75))
        assertEquals(Color.WHITE, both.getPixel(lineEnd - border + 1, 75))
        assertEquals(Color.BLACK, both.getPixel(lineEnd - border, 75))
        assertEquals(Color.BLACK, both.getPixel(lineEnd + 1, 75))
        assertEquals(Color.BLACK, both.getPixel(lineEnd, 0))
    }

    private fun pressed(setup: InkButton.() -> Unit) = InkButton(context).apply(setup).apply { isPressed = true }
}
