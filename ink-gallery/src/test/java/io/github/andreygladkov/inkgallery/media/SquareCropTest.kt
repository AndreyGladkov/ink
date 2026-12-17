package io.github.andreygladkov.inkgallery.media

import android.graphics.Color
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SquareCropTest {
    @Test fun aTallPictureDrawnOnlyNearItsBottomIsCutAsCloseToTheMiddleAsHoldsTheDrawing() {
        val picture = blank(40, 80).also { draw(it, 40, rows = 60 until 78, columns = 5 until 35) }
        assertEquals(39, SquareCrop.start(picture, 40, 80))
    }

    @Test fun aWidePictureDrawnOnlyAtItsLeftIsCutThere() {
        val picture = blank(90, 30).also { draw(it, 90, rows = 5 until 25, columns = 2 until 12) }
        val start = SquareCrop.start(picture, 90, 30)
        assertTrue(start <= 2 && start + 30 >= 12, "square starts at $start")
    }

    @Test fun aPictureBusyAllOverOrBlankKeepsItsMiddle() {
        val random = Random(7)
        val photo = IntArray(40 * 80) { Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256)) }
        assertEquals(20, SquareCrop.start(photo, 40, 80))
        assertEquals(20, SquareCrop.start(blank(40, 80), 40, 80))
    }

    @Test fun aSquarePictureIsTakenWhole() {
        assertEquals(0, SquareCrop.start(blank(30, 30).also { draw(it, 30, rows = 25 until 29, columns = 0 until 30) }, 30, 30))
    }

    @Test fun theMiddleWinsUnlessAnotherSquareHasClearlyMoreDetail() {
        assertEquals(3, SquareCrop.start(longArrayOf(10, 10, 10, 10, 10, 10, 10, 11, 0), 3))
        assertEquals(5, SquareCrop.start(longArrayOf(0, 0, 0, 10, 10, 10, 10, 30, 0), 3))
    }

    private fun blank(width: Int, height: Int) = IntArray(width * height) { Color.WHITE }

    private fun draw(pixels: IntArray, width: Int, rows: IntRange, columns: IntRange) {
        for (y in rows) for (x in columns) pixels[y * width + x] = if ((x + y) % 2 == 0) Color.BLACK else Color.WHITE
    }
}
