package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.eink.InkPixels
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
class InkTextViewTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After fun pixelsOff() {
        InkPixels.face = null
    }

    @Test fun aPixelStepMovesTheSizeByOneGridStepAndNeverBelowOne() {
        InkPixels.face = Typeface.DEFAULT
        val full = InkTextView(context).apply { isPixel = true }.textSize
        assertEquals(full - InkPixels.faceGrid, InkTextView(context).apply { isPixel = true; pixelStep = -1 }.textSize)
        assertEquals(InkPixels.faceGrid.toFloat(), InkTextView(context).apply { isPixel = true; pixelStep = -100 }.textSize)
    }

    @Test fun withoutThePixelLookTheStepChangesNothing() {
        val plain = InkTextView(context).textSize
        assertEquals(plain, InkTextView(context).apply { isPixel = true; pixelStep = -1 }.textSize)
    }
}
