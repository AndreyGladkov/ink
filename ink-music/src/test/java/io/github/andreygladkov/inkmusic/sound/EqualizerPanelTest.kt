package io.github.andreygladkov.inkmusic.sound

import kotlin.test.Test
import kotlin.test.assertEquals

class EqualizerPanelTest {
    @Test fun frequenciesAreShortWithKilohertzAsK() {
        assertEquals(listOf("68", "972", "2k", "3.6k", "14k"), listOf(68, 972, 2000, 3600, 14000).map(EqualizerPanel::frequencyLabel))
    }

    @Test fun levelsAreSignedWholeDecibels() {
        assertEquals(listOf("+5", "0", "-1"), listOf(500, 0, -100).map(EqualizerPanel::levelLabel))
    }
}
