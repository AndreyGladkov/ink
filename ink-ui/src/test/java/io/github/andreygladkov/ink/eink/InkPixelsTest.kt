package io.github.andreygladkov.ink.eink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.inkPrefs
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
class InkPixelsTest {
    private val paint = Paint().apply {
        isAntiAlias = false
        color = Color.BLACK
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After fun detach() = InkPixels.detach()

    @Test fun anAttachedAppIsInThePixelLookUntilTheUserTurnsItOff() {
        assertFalse(InkPixels.isOn)
        InkPixels.attach(context)
        assertTrue(InkPixels.isOn)
        context.inkPrefs().edit(commit = true) { putBoolean(InkPixels.PREF_PIXELS, false) }
        InkPixels.refresh(context)
        assertFalse(InkPixels.isOn)
        assertTrue(InkPixels.isAvailable)
    }

    @Test fun anAppThatNeverAttachedStaysPlainWhateverThePreference() {
        context.inkPrefs().edit(commit = true) { putBoolean(InkPixels.PREF_PIXELS, true) }
        InkPixels.refresh(context)
        assertFalse(InkPixels.isOn)
    }

    @Test fun aSizeIsRoundedToWholePixelsOfTheFace() {
        assertEquals(40f, InkPixels.sizePx(40.5f))
        assertEquals(48f, InkPixels.sizePx(45f))
        assertEquals(8f, InkPixels.sizePx(1f))
    }

    @Test fun aRectLeavesOutItsCornerSquaresOnlyWhereItIsRounded() {
        val bitmap = Bitmap.createBitmap(20, 10, Bitmap.Config.ARGB_8888)
        InkPixels.drawRect(Canvas(bitmap), 0f, 0f, 20f, 10f, 2f, paint, cutsRight = false)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(1, 1))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(1, 8))
        assertEquals(Color.BLACK, bitmap.getPixel(2, 0))
        assertEquals(Color.BLACK, bitmap.getPixel(0, 2))
        assertEquals(Color.BLACK, bitmap.getPixel(19, 0))
        assertEquals(Color.BLACK, bitmap.getPixel(19, 9))
    }
}
