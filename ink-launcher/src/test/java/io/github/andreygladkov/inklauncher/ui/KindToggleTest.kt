package io.github.andreygladkov.inklauncher.ui

import android.app.Application
import android.graphics.Color
import android.os.VibratorManager
import androidx.core.graphics.get
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.inklauncher.screentime.TimeKind
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class KindToggleTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun aTapAsksToFlipTheKindAndReadsAsACheckbox() {
        val asked = mutableListOf<Pair<TimeKind, Boolean>>()
        val toggle = KindToggle(context, TimeKind.TOTAL) { kind, shown -> asked += kind to shown }
        toggle.performClick()
        toggle.isOn = false
        toggle.performClick()
        assertEquals(listOf(TimeKind.TOTAL to false, TimeKind.TOTAL to true), asked)
        val node = toggle.createAccessibilityNodeInfo()
        assertEquals("Всего", toggle.contentDescription)
        assertTrue(node.isCheckable && !node.isChecked)
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun everyNameFitsHalfASmallScreenInTheLargestBoldText() {
        context.inkPrefs().edit().putFloat(InkStyle.PREF_TEXT_SIZE_SP, InkStyle.TEXT_SIZES_SP.max()).putInt(InkStyle.PREF_WEIGHT, 700).commit()
        val toggles = TimeKind.entries.map { kind -> KindToggle(context, kind) { _, _ -> }.apply { setBackgroundColor(Color.WHITE) } }
        val images = toggles.map { render(it, 216, 60) }
        images.forEach { image -> assertTrue((210 until 216).all { x -> (0 until 60).all { y -> image[x, y] == Color.WHITE } }) }
    }

    @Test fun pressingItVibratesLikeAButton() {
        val toggle = KindToggle(context, TimeKind.DRIFTING) { _, _ -> }
        toggle.isPressed = true
        assertTrue(shadowOf(context.getSystemService(VibratorManager::class.java).defaultVibrator).isVibrating)
    }

    @Test fun everyKindOnOrOffAndPressedIsPureBlackAndWhite() {
        TimeKind.entries.forEach { kind ->
            val toggle = KindToggle(context, kind) { _, _ -> }.apply { setBackgroundColor(Color.WHITE) }
            listOf(true, false).forEach { on ->
                toggle.isOn = on
                toggle.isPressed = false
                assertPureBlackAndWhite(render(toggle, 400, 120))
                toggle.isPressed = true
                assertPureBlackAndWhite(render(toggle, 400, 120))
            }
        }
    }
}
