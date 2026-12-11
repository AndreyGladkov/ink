package io.github.andreygladkov.ink.eink

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.R
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PixelIconsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After fun pixelsOff() {
        InkPixels.face = null
    }

    @Test fun switchingTheLookRedrawsAnIconAlreadyDrawn() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val plain = MonochromeIcons.bitmap(context, R.drawable.ic_chevron_left, 63, Color.BLACK)
        InkPixels.face = Typeface.DEFAULT
        val pixel = MonochromeIcons.bitmap(context, R.drawable.ic_chevron_left, 63, Color.BLACK)
        assertFalse(plain.sameAs(pixel))
    }

    @Test fun everyMaskIsASquareOfPixelsAndGaps() {
        PixelIcons.masks.forEach { (name, mask) ->
            assertEquals(PixelIcons.GRID, mask.size, name)
            mask.forEach { line ->
                assertEquals(PixelIcons.GRID, line.length, name)
                assertTrue(line.all { it == '#' || it == '.' }, name)
            }
        }
    }

    @Test fun withThePixelLookAnIconIsDrawnFromItsMask() {
        InkPixels.face = Typeface.DEFAULT
        val size = PixelIcons.GRID * 7
        val bitmap = MonochromeIcons.bitmap(context, R.drawable.ic_chevron_left, size, Color.BLACK)
        val pixels = IntArray(size * size).also { bitmap.getPixels(it, 0, size, 0, 0, size, size) }
        assertTrue(pixels.all { it == Color.BLACK || it == Color.TRANSPARENT })
        val mask = PixelIcons.masks.getValue("ic_chevron_left")
        mask.forEachIndexed { row, line ->
            line.forEachIndexed { column, mark ->
                val centre = bitmap.getPixel(column * 7 + 3, row * 7 + 3)
                assertEquals(if (mark == '#') Color.BLACK else Color.TRANSPARENT, centre, "row $row, column $column")
            }
        }
    }

    @Test fun withoutThePixelLookTheDrawableIsDrawn() {
        assertTrue(!PixelIcons.has("ic_chevron_left"))
    }
}
