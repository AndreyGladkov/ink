package io.github.andreygladkov.inkphone.call

import android.view.MotionEvent.ACTION_CANCEL
import android.view.MotionEvent.ACTION_DOWN
import android.view.MotionEvent.ACTION_MOVE
import android.view.MotionEvent.ACTION_UP
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PocketGuardTest {
    private val guard = PocketGuard()

    @BeforeTest fun showButtons() = guard.settleFrom(SHOWN)

    @Test fun tapAfterTheButtonsSettlePasses() {
        assertEquals(listOf(TouchVerdict.PASS, TouchVerdict.PASS), tap(SHOWN + SETTLE_MS))
    }

    @Test fun tapRightAfterTheButtonsAppearIsDropped() {
        assertEquals(listOf(TouchVerdict.DROP, TouchVerdict.DROP), tap(SHOWN + SETTLE_MS - 1))
    }

    @Test fun gestureStartedTooEarlyStaysDroppedAfterSettling() {
        guard.verdict(ACTION_DOWN, SHOWN + 100, guarding = true)
        assertEquals(TouchVerdict.DROP, guard.verdict(ACTION_UP, SHOWN + SETTLE_MS * 4, guarding = true))
    }

    @Test fun coveredSensorDropsTouches() {
        guard.onProximity(distance = 0f, maximumRange = 5f)
        assertEquals(listOf(TouchVerdict.DROP, TouchVerdict.DROP), tap(LATER))
    }

    @Test fun uncoveredSensorLetsTouchesThrough() {
        guard.onProximity(distance = 0f, maximumRange = 5f)
        guard.onProximity(distance = 5f, maximumRange = 5f)
        assertEquals(listOf(TouchVerdict.PASS, TouchVerdict.PASS), tap(LATER))
    }

    @Test fun coveringTheSensorMidPressCancelsIt() {
        assertEquals(TouchVerdict.PASS, guard.verdict(ACTION_DOWN, LATER, guarding = true))
        guard.onProximity(distance = 0f, maximumRange = 5f)
        assertEquals(TouchVerdict.CANCEL, guard.verdict(ACTION_MOVE, LATER + 10, guarding = true))
        assertEquals(TouchVerdict.DROP, guard.verdict(ACTION_UP, LATER + 20, guarding = true))
    }

    @Test fun nextGestureIsJudgedAfresh() {
        guard.onProximity(distance = 0f, maximumRange = 5f)
        tap(LATER)
        guard.onProximity(distance = 5f, maximumRange = 5f)
        assertEquals(listOf(TouchVerdict.PASS, TouchVerdict.PASS), tap(LATER + 1_000))
    }

    @Test fun cancelEndsABlockedGesture() {
        guard.verdict(ACTION_DOWN, SHOWN, guarding = true)
        guard.verdict(ACTION_CANCEL, SHOWN + 10, guarding = true)
        assertEquals(TouchVerdict.PASS, guard.verdict(ACTION_DOWN, LATER, guarding = true))
    }

    @Test fun stoppedSensorNoLongerCountsAsCovered() {
        guard.onProximity(distance = 0f, maximumRange = 5f)
        guard.onSensorStopped()
        assertEquals(listOf(TouchVerdict.PASS, TouchVerdict.PASS), tap(LATER))
    }

    @Test fun nothingIsGuardedOutsideRinging() {
        guard.onProximity(distance = 0f, maximumRange = 5f)
        assertEquals(listOf(TouchVerdict.PASS, TouchVerdict.PASS), tap(SHOWN, guarding = false))
    }

    private fun tap(at: Long, guarding: Boolean = true) = listOf(
        guard.verdict(ACTION_DOWN, at, guarding),
        guard.verdict(ACTION_UP, at + 50, guarding),
    )

    private companion object {
        const val SHOWN = 10_000L
        const val LATER = SHOWN + 5_000L
    }
}
