package io.github.andreygladkov.ink.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PickingTest {
    private val picking = Picking<Long>()
    private val shown = listOf(5L, 3L, 2L)

    @Test fun startingPicksTheRowItStartedOn() {
        picking.start(3)
        assertTrue(picking.isActive)
        assertTrue(3L in picking)
        assertEquals(1, picking.size)
    }

    @Test fun aTapPicksARowAndTheNextLetsItGo() {
        picking.start(3)
        picking.toggle(5)
        assertTrue(5L in picking)
        picking.toggle(5)
        assertFalse(5L in picking)
    }

    @Test fun pickingAllTakesEveryShownRowAndClearingKeepsPicking() {
        picking.start(3)
        picking.pickAll(shown)
        assertTrue(picking.allPicked(shown))
        assertEquals(3, picking.size)
        picking.clear()
        assertFalse(picking.allPicked(shown))
        assertTrue(picking.isActive)
    }

    @Test fun nothingShownIsNeverAllPicked() {
        picking.start(3)
        assertFalse(picking.allPicked(emptyList()))
    }

    @Test fun rowsNoLongerShownAreLetGo() {
        picking.start(3)
        picking.toggle(9)
        picking.keepOnly(shown)
        assertEquals(1, picking.size)
        assertFalse(9L in picking)
    }

    @Test fun stoppingLetsEverythingGo() {
        picking.start(3)
        picking.stop()
        assertFalse(picking.isActive)
        assertEquals(0, picking.size)
    }
}
