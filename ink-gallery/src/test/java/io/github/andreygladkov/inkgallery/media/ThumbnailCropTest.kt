package io.github.andreygladkov.inkgallery.media

import android.graphics.Color
import android.graphics.Rect
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class ThumbnailCropTest {
    @Test fun aTallPictureDrawnOnlyNearItsBottomIsCutAsCloseToTheMiddleAsHoldsTheDrawing() {
        val picture = blank(40, 80).also { draw(it, 40, rows = 60 until 78, columns = 5 until 35) }
        assertEquals(Rect(0, 39, 40, 79), ThumbnailCrop.rect(picture, 40, 80, 1, 1))
    }

    @Test fun aWidePictureDrawnOnlyAtItsLeftIsCutThere() {
        val picture = blank(90, 30).also { draw(it, 90, rows = 5 until 25, columns = 2 until 12) }
        val cut = ThumbnailCrop.rect(picture, 90, 30, 1, 1)
        assertTrue(cut.left <= 2 && cut.right >= 12 && cut.width() == 30 && cut.height() == 30, "cut $cut")
    }

    @Test fun aPictureBusyAllOverOrBlankKeepsItsMiddle() {
        val random = Random(7)
        val photo = IntArray(40 * 80) { Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256)) }
        assertEquals(Rect(0, 20, 40, 60), ThumbnailCrop.rect(photo, 40, 80, 1, 1))
        assertEquals(Rect(0, 20, 40, 60), ThumbnailCrop.rect(blank(40, 80), 40, 80, 1, 1))
    }

    @Test fun aSquarePictureIsTakenWhole() {
        assertEquals(Rect(0, 0, 30, 30), ThumbnailCrop.rect(blank(30, 30).also { draw(it, 30, rows = 25 until 29, columns = 0 until 30) }, 30, 30, 1, 1))
    }

    @Test fun aCellTallerThanItIsWideCutsTheSidesOfASquarePictureWhereItsDetailIs() {
        val picture = blank(60, 60).also { draw(it, 60, rows = 10 until 50, columns = 2 until 30) }
        val cut = ThumbnailCrop.rect(picture, 60, 60, 200, 300)
        assertTrue(cut.left <= 2 && cut.right >= 30 && cut.width() == 40 && cut.height() == 60, "cut $cut")
    }

    @Test fun aWideCellCutsTheTopAndBottomOfASquarePicture() {
        assertEquals(Rect(0, 15, 60, 45), ThumbnailCrop.rect(blank(60, 60), 60, 60, 200, 100))
    }

    @Test fun theMiddleWinsUnlessAnotherSquareHasClearlyMoreDetail() {
        assertEquals(3, ThumbnailCrop.start(longArrayOf(10, 10, 10, 10, 10, 10, 10, 11, 0), 3))
        assertEquals(5, ThumbnailCrop.start(longArrayOf(0, 0, 0, 10, 10, 10, 10, 30, 0), 3))
    }

    private fun blank(width: Int, height: Int) = IntArray(width * height) { Color.WHITE }

    private fun draw(pixels: IntArray, width: Int, rows: IntRange, columns: IntRange) {
        for (y in rows) for (x in columns) pixels[y * width + x] = if ((x + y) % 2 == 0) Color.BLACK else Color.WHITE
    }
}
