package io.github.andreygladkov.inklauncher.ui

import android.content.Context
import android.os.VibratorManager
import android.view.View
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.find
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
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

    private fun dots(bar: PagerBar) = bar.find<View>().single { it.javaClass.simpleName == "PageDots" }
}
