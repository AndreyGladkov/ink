package io.github.andreygladkov.inkmusic

import io.github.andreygladkov.ink.eink.PixelIcons
import io.github.andreygladkov.ink.eink.InkPixels
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class MusicPixelIconsTest {
    @Test fun theAppStartsInThePixelLookWithAPixelIconForEachOfItsOwn() {
        assertTrue(InkPixels.isOn)
        val icons = R.drawable::class.java.fields.map { it.name }.filter { it.startsWith("ic_") && it != "ic_launcher_foreground" }
        assertEquals(emptyList(), icons.filterNot { it in PixelIcons.masks })
    }
}
