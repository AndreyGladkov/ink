package io.github.andreygladkov.inkmusic.sound

import android.app.Activity
import android.app.Application
import android.graphics.PointF
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class EqualizerActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val spec = EqualizerSpec(
        bandsHz = listOf(68, 165, 400, 972, 2000, 6000, 14000),
        levels = -1500..1500,
        presets = listOf(EqualizerSpec.Preset("Normal", listOf(300, 0, 0, 0, 0, 0, 300)), EqualizerSpec.Preset("Rock", listOf(500, 300, -100, 300, 500, 0, 0))),
        hasBass = true,
    )

    @Before fun phone() {
        EqualizerSpec.forget()
        EqualizerSpec.read = { spec }
    }

    @After fun forget() = EqualizerSpec.forget()

    @Test fun theArrowGoesBack() {
        val activity = open()
        contentRoot(activity).find<InkButton>().single { it.contentDescription == "Назад" }.performClick()
        assertTrue(activity.isFinishing)
    }

    @Test fun whileOffItShowsOnlyTheSwitch() {
        val activity = open()
        assertTrue("Аудиокниги всегда играют без эквалайзера." in texts(activity))
        assertTrue(contentRoot(activity).find<EqualizerPanel>().isEmpty())

        val switch = contentRoot(activity).find<OnOffSwitch>().single()
        assertFalse(switch.isChecked)
        switch.performClick()
        assertTrue(Sound.of(context).isOn)
        assertEquals(1, contentRoot(activity).find<EqualizerPanel>().size)
        assertTrue(contentRoot(activity).find<OnOffSwitch>().single().isChecked)

        contentRoot(activity).find<OnOffSwitch>().single().performClick()
        assertFalse(Sound.of(context).isOn)
        assertTrue(contentRoot(activity).find<EqualizerPanel>().isEmpty())
    }

    @Test fun thePanelTheBassAndThePresetFitOnePage() {
        Sound.save(context, Sound(isOn = true, preset = 1))
        val activity = open()
        assertEquals(1, contentRoot(activity).find<InkPagedList>().single().pageCount)
        assertEquals(listOf(500, 300, -100, 300, 500, 0, 0), panel(activity).levels)
        assertEquals("Рок", presetName(activity))
        assertTrue(contentRoot(activity).find<InkButton>().any { it.isShown && it.text.toString() == "3" })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun aTapAboveTheLevelRaisesItAStepAndOneBelowLowersIt() {
        Sound.save(context, Sound(isOn = true, preset = 1))
        val activity = open()
        val panel = panel(activity)
        tap(panel, panel.pointOf(6, 1500))
        assertEquals(Sound(isOn = true, preset = Sound.CUSTOM, custom = listOf(500, 300, -100, 300, 500, 0, 100)), Sound.of(context))
        assertEquals(listOf(500, 300, -100, 300, 500, 0, 100), panel.levels)
        assertEquals("Свой", presetName(activity))
        assertTrue("14 кГц +1 дБ" in panel.contentDescription)

        tap(panel, panel.pointOf(0, 400))
        tap(panel, panel.pointOf(0, -1500))
        assertEquals(300, Sound.of(context).custom[0])
    }

    @Test fun aLevelStopsAtTheEndOfTheRange() {
        Sound.save(context, Sound(isOn = true, custom = listOf(1500, -1500, 0, 0, 0, 0, 0)))
        val activity = open()
        val panel = panel(activity)
        tap(panel, panel.pointOf(0, 1500).apply { y -= 20 })
        tap(panel, panel.pointOf(1, -1500).apply { y += 20 })
        assertEquals(listOf(1500, -1500, 0, 0, 0, 0, 0), Sound.of(context).custom)
    }

    @Test fun theArrowsStepThroughThePresetsInARingAndPlayEachAtOnce() {
        Sound.save(context, Sound(isOn = true, custom = listOf(100, 0, 0, 0, 0, 0, 0)))
        val activity = open()
        assertEquals("Свой", presetName(activity))

        arrow(activity, "Следующий пресет").performClick()
        assertEquals("Обычный", presetName(activity))
        assertEquals(0, Sound.of(context).preset)
        assertEquals(listOf(300, 0, 0, 0, 0, 0, 300), panel(activity).levels)

        arrow(activity, "Предыдущий пресет").performClick()
        arrow(activity, "Предыдущий пресет").performClick()
        assertEquals("Рок", presetName(activity))
        assertEquals(1, Sound.of(context).preset)
        assertEquals(listOf(500, 300, -100, 300, 500, 0, 0), panel(activity).levels)

        arrow(activity, "Следующий пресет").performClick()
        assertEquals(Sound(isOn = true, preset = Sound.CUSTOM, custom = listOf(100, 0, 0, 0, 0, 0, 0)), Sound.of(context))
        assertEquals(listOf(100, 0, 0, 0, 0, 0, 0), panel(activity).levels)
    }

    @Test fun theBassHasItsSteps() {
        Sound.save(context, Sound(isOn = true))
        val activity = open()
        contentRoot(activity).find<InkButton>().first { it.isShown && it.text.toString() == "3" }.performClick()
        assertEquals(3, Sound.of(context).bass)
    }

    @Test fun aPhoneWithoutAnEqualizerSaysSo() {
        EqualizerSpec.read = { null }
        val activity = open()
        assertTrue("На этом телефоне нет эквалайзера." in texts(activity))
        assertTrue(contentRoot(activity).find<OnOffSwitch>().isEmpty())
    }

    @Test fun anEqualizerWithoutBandsCountsAsNone() {
        EqualizerSpec.read = { spec.copy(bandsHz = emptyList(), presets = emptyList()) }
        val activity = open()
        assertTrue("На этом телефоне нет эквалайзера." in texts(activity))
    }

    private fun open(): Activity = Robolectric.buildActivity(EqualizerActivity::class.java).setup().get()

    private fun panel(activity: Activity) = contentRoot(activity).find<EqualizerPanel>().single()

    private fun tap(panel: EqualizerPanel, at: PointF) = listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
        panel.dispatchTouchEvent(MotionEvent.obtain(0, 0, action, at.x, at.y, 0))
    }

    private fun presetName(activity: Activity) = contentRoot(activity).find<PresetSwitch>().single().find<InkButton>()[1].text.toString()

    private fun arrow(activity: Activity, description: String) =
        contentRoot(activity).find<InkButton>().single { it.isShown && it.contentDescription == description }

    private fun texts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }
}
