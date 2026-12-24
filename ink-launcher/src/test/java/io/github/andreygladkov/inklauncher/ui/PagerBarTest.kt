package io.github.andreygladkov.inklauncher.ui

import android.content.Context
import android.graphics.Color
import android.os.VibratorManager
import android.view.View
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inklauncher.R
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PagerBarTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator

    @Test fun pressingTheDotsThatOpenAllAppsVibratesLikeAButton() {
        var opened = 0
        val dots = dots(PagerBar(context, {}, {}) { opened++ })
        dots.isPressed = true
        assertTrue(shadowOf(vibrator).isVibrating)
        dots.performClick()
        assertEquals(1, opened)
    }

    @Test fun dotsThatOpenNothingStayStill() {
        dots(PagerBar(context, {}, {})).isPressed = true
        assertFalse(shadowOf(vibrator).isVibrating)
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun dotsThatDoNotFitBesideAnAddedButtonGiveWayToTheNumber() {
        val bar = PagerBar(context, {}, {}).apply { addView(iconButton(context, R.drawable.ic_search, "Поиск")) }
        for (count in 2..9) {
            bar.show(count - 1, count, hasPrev = true, hasNext = false)
            val picture = render(bar, SMALL_WIDTH, 84)
            val room = dots(bar).parent as View
            val inked = (room.left until room.right).filter { x -> (0 until picture.height).any { y -> picture.getPixel(x, y) == Color.BLACK } }
            assertTrue(inked.last() < room.right - 1, "$count runs into the arrow")
            assertTrue(SMALL_WIDTH - inked.first() - inked.last() in -20..20, "$count is off the middle")
        }
    }

    private fun dots(bar: PagerBar) = bar.find<View>().single { it.javaClass.simpleName == "PageDots" }
}
