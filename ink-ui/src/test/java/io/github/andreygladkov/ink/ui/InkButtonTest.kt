package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Color
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InkButtonTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun aNewTextKeepsThePaddingSetOnTheButton() {
        val button = InkButton(context).apply {
            text = "Входящие"
            setPadding(20, 0, 20, 0)
        }
        button.text = "Входящие 1"
        assertEquals(listOf(20, 0, 20, 0), listOf(button.paddingLeft, button.paddingTop, button.paddingRight, button.paddingBottom))
    }

    @Test fun pressedBorderedButtonKeepsItsRoundedCorners() {
        val bitmap = render(pressed { isBordered = true }, width = 300, height = 150)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
        assertEquals(Color.BLACK, bitmap.getPixel(150, 2))
    }

    @Test fun pressedBorderlessButtonFillsItsCellWithRoundedCorners() {
        val bitmap = render(pressed { isBordered = false }, width = 300, height = 150)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
        assertEquals(Color.BLACK, bitmap.getPixel(0, 75))
        assertEquals(Color.BLACK, bitmap.getPixel(150, 0))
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

    @Test fun aSelectedLoneIconIsInvertedOnARoundedPlateAroundIt() {
        val density = context.resources.displayMetrics.density
        val button = iconButton(context, R.drawable.ic_chevron_left, "Назад").apply { isSelected = true }
        val bitmap = render(button, width = 300, height = 150)
        val side = ((24 + 2 * 8) * density).roundToInt()
        val left = (300 - side) / 2
        val top = (150 - side) / 2
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(left - 2, 75))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(150, top - 2))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(left, top))
        assertEquals(Color.BLACK, bitmap.getPixel(left + 2, 75))
        assertEquals(Color.BLACK, bitmap.getPixel(150, top + 2))
        assertEquals(Color.BLACK, bitmap.getPixel(left + side - 3, top + side - side / 4))
    }

    @Test fun aSelectedIconWithAShortLabelBesideItIsInvertedOnOnePlateAroundBoth() {
        val button = arrowWithBadge(ViewGroup.LayoutParams.WRAP_CONTENT)
        val bitmap = render(button, width = 300, height = 150)
        val dark = (0 until 300).filter { x -> bitmap.getPixel(x, 75) == Color.BLACK }
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 75))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(299, 75))
        assertTrue(dark.last() - dark.first() < 250, "plate spans ${dark.first()}..${dark.last()}")
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(dark.first(), 2))
    }

    @Test fun aSelectedRowStretchedToItsParentStillFillsItsCell() {
        val bitmap = render(arrowWithBadge(ViewGroup.LayoutParams.MATCH_PARENT), width = 300, height = 150)
        assertEquals(Color.BLACK, bitmap.getPixel(0, 75))
        assertEquals(Color.BLACK, bitmap.getPixel(299, 75))
        assertEquals(Color.BLACK, bitmap.getPixel(150, 149))
    }

    private fun arrowWithBadge(width: Int) = InkButton(context).apply {
        icon = R.drawable.ic_chevron_left
        iconPosition = InkButton.IconPosition.START
        text = "3"
        isBordered = false
        isSelected = true
        layoutParams = ViewGroup.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun pressed(setup: InkButton.() -> Unit) = InkButton(context).apply(setup).apply { isPressed = true }
}
