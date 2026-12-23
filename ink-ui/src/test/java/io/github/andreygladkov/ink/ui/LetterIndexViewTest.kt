package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Color
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class LetterIndexViewTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val density = context.resources.displayMetrics.density

    @Test fun aLabelFilesUnderItsFirstLetterAndDigitsUnderOther() {
        assertEquals("Т", LetterIndexView.letterOf("«телеграм»"))
        assertEquals("G", LetterIndexView.letterOf("gmail"))
        assertEquals(LetterIndexView.OTHER, LetterIndexView.letterOf("2ГИС"))
        assertEquals(LetterIndexView.OTHER, LetterIndexView.letterOf("…"))
    }

    @Test fun indexIsSeparatedBySpaceNotByLine() {
        val index = LetterIndexView(context) {}.apply {
            setBackgroundColor(Color.WHITE)
            letters = listOf("А", "Б", "В")
        }
        val bitmap = render(index, width = (48 * density).toInt(), height = 600)
        assertPureBlackAndWhite(bitmap)
        assertTrue((0 until bitmap.height).all { bitmap.getPixel(0, it) == Color.WHITE })
    }

    @Test fun currentLetterIsInvertedAcrossTheWholeSlot() {
        val index = LetterIndexView(context) {}.apply {
            setBackgroundColor(Color.WHITE)
            letters = listOf("А", "Б", "В")
            current = "Б"
        }
        val bitmap = render(index, width = (48 * density).toInt(), height = 300)
        assertTrue(bitmap.getPixel(0, 150) == Color.BLACK && bitmap.getPixel(bitmap.width - 1, 150) == Color.BLACK)
        assertTrue(bitmap.getPixel(0, 50) == Color.WHITE)
    }

    @Test fun fewLettersStandTogetherAtTheTopAndTheRoomBelowThemPicksNothing() {
        val picked = mutableListOf<String>()
        val index = LetterIndexView(context) { picked += it }.apply {
            setBackgroundColor(Color.WHITE)
            letters = listOf("А", "Б")
            current = "А"
        }
        val bitmap = render(index, width = (48 * density).toInt(), height = 1200)
        val slot = (48 * density).toInt()
        assertEquals(Color.BLACK, bitmap.getPixel(0, slot / 2))
        assertTrue((slot + 1 until bitmap.height).all { bitmap.getPixel(0, it) == Color.WHITE })
        fun touch(y: Float) = index.dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, 5f, y, 0))
        touch(slot * 1.5f)
        touch(1000f)
        assertEquals(listOf("Б"), picked)
    }
}
