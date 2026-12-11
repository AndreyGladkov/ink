package io.github.andreygladkov.inkmusic.sound

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
class SoundLabelsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun bandsAreInHertzThenKilohertz() {
        assertEquals(listOf("60 Гц", "910 Гц", "3,6 кГц", "14 кГц"), listOf(60, 910, 3600, 14000).map { SoundLabels.frequency(context, it) })
    }

    @Test fun levelsAreSignedWholeDecibels() {
        assertEquals(listOf("+3 дБ", "0 дБ", "−2 дБ"), listOf(300, 0, -200).map { SoundLabels.level(context, it) })
    }

    @Test fun knownPresetsAreTranslatedAndOthersKeepTheirName() {
        assertEquals("Хеви-метал", SoundLabels.preset(context, "Heavy Metal"))
        assertEquals("Хип-хоп", SoundLabels.preset(context, "HipHop\u0000 "))
        assertEquals("Vendor Bass", SoundLabels.preset(context, "Vendor Bass"))
    }
}
