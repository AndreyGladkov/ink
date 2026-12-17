package io.github.andreygladkov.inklauncher.screentime

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class TimeKindTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun everyKindIsShownUntilHiddenAndKeepsItsPlaceWhenShownAgain() {
        assertEquals(TimeKind.entries, TimeKind.shown(context))
        assertTrue(TimeKind.setShown(context, TimeKind.ON_PURPOSE, false))
        assertTrue(TimeKind.setShown(context, TimeKind.TOTAL, false))
        assertEquals(listOf(TimeKind.DRIFTING, TimeKind.UNCOUNTED), TimeKind.shown(context))
        assertTrue(TimeKind.setShown(context, TimeKind.ON_PURPOSE, true))
        assertEquals(listOf(TimeKind.DRIFTING, TimeKind.ON_PURPOSE, TimeKind.UNCOUNTED), TimeKind.shown(context))
    }

    @Test fun theLastKindShownCannotBeHidden() {
        listOf(TimeKind.DRIFTING, TimeKind.ON_PURPOSE, TimeKind.UNCOUNTED).forEach { TimeKind.setShown(context, it, false) }
        assertFalse(TimeKind.setShown(context, TimeKind.TOTAL, false))
        assertEquals(listOf(TimeKind.TOTAL), TimeKind.shown(context))
    }

    @Test fun eachKindReadsItsOwnTimeOfTheDay() {
        val day = DayUsage(Span(0, 1), drifting = 1, onPurpose = 2, unlocks = 0, uncounted = 4)
        assertEquals(listOf(1L, 2L, 4L, 7L), TimeKind.entries.map { it.of(day) })
    }
}
