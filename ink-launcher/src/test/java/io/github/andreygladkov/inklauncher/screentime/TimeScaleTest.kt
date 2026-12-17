package io.github.andreygladkov.inklauncher.screentime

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
class TimeScaleTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun theScaleTakesTheSmallestRoundStepThatReachesTheLongestTimeInFourLines() {
        assertEquals(TimeScale(5, 1), TimeScale.of(0))
        assertEquals(TimeScale(5, 3), TimeScale.of(12 * MINUTE))
        assertEquals(TimeScale(20, 4), TimeScale.of(61 * MINUTE))
        assertEquals(TimeScale(60, 4), TimeScale.of(3 * HOUR + 5 * MINUTE))
        assertEquals(TimeScale(360, 4), TimeScale.of(19 * HOUR))
        assertEquals(TimeScale(360, 4), TimeScale.of(24 * HOUR))
        assertEquals(TimeScale(480, 4), TimeScale.of(25 * HOUR))
        assertEquals(TimeScale(1440, 3), TimeScale.of(50 * HOUR))
    }

    @Test fun linesOnTheHourReadAsHoursAndTheRestAsMinutes() {
        val scale = TimeScale(30, 4)
        assertEquals(listOf("30 мин", "1 ч", "90 мин", "2 ч"), (1..4).map { scale.label(context, it) })
        assertEquals(2 * HOUR, scale.topMs)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
    }
}
