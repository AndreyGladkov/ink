package io.github.andreygladkov.inkmusic.play

import androidx.media3.common.C
import kotlin.test.Test
import kotlin.test.assertEquals

class DurationsTest {
    @Test fun minutesAndSecondsWithHoursOnlyWhenNeeded() {
        assertEquals("0:00", Durations.format(0))
        assertEquals("4:05", Durations.format(245_999))
        assertEquals("1:02:03", Durations.format(3_723_000))
        assertEquals("–:––", Durations.format(C.TIME_UNSET))
        assertEquals("1:23 / 4:56", Durations.position(83_000, 296_000))
    }
}
