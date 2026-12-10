package io.github.andreygladkov.inkmusic.sound

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class SoundTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun isOffAndFlatUntilSet() = assertEquals(Sound(), Sound.of(context))

    @Test fun keepsWhatWasSaved() {
        val sound = Sound(isOn = true, preset = Sound.CUSTOM, custom = listOf(300, 0, -200, 0, 1500), bass = 3)
        Sound.save(context, sound)
        assertEquals(sound, Sound.of(context))
    }

    @Test fun aBandLevelKeepsTheOtherShownLevelsAndMakesTheSoundCustom() {
        val set = Sound(isOn = true, preset = 4, bass = 2).withLevel(listOf(300, 0, 0, 0, 300), 1, -100, -1500..1500)
        assertEquals(Sound(isOn = true, preset = Sound.CUSTOM, custom = listOf(300, -100, 0, 0, 300), bass = 2), set)
    }

    @Test fun aBandLevelIsAWholeDecibelInRange() {
        assertEquals(listOf(400), Sound().withLevel(listOf(0), 0, 440, -1500..1500).custom)
        assertEquals(listOf(1200), Sound().withLevel(listOf(0), 0, 1500, -1200..1200).custom)
    }

    @Test fun theBassStepsSpanTheWholeStrength() {
        assertEquals(listOf(0, 200, 400, 600, 800, 1000), Sound.BASS_STEPS.map(Sound::bassStrength))
    }
}
