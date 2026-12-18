package io.github.andreygladkov.inkphone.calllog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CallLogSelectionTest {
    private fun call(id: Long) = CallLogEntry(id, "+7701000000$id", null, CallType.MISSED, id, 0)
    private val mom = CallLogGroup(listOf(call(5), call(4)))
    private val work = CallLogGroup(listOf(call(3)))
    private val unknown = CallLogGroup(listOf(call(2), call(1)))
    private val shown = listOf(mom, work, unknown)
    private val selection = CallLogSelection()

    @Test fun startingOnARowPicksIt() {
        selection.start(work)
        assertTrue(selection.isActive)
        assertTrue(work in selection)
        assertEquals(1, selection.size)
    }

    @Test fun startingFromTheHeaderPicksNothing() {
        selection.start()
        assertTrue(selection.isActive)
        assertEquals(0, selection.size)
    }

    @Test fun aRowIsPickedAndLetGoByTapping() {
        selection.start()
        selection.toggle(mom)
        assertTrue(mom in selection)
        selection.toggle(mom)
        assertFalse(mom in selection)
    }

    @Test fun aRowDeletesEveryCallGroupedInIt() {
        selection.start(mom)
        selection.toggle(unknown)
        assertEquals(listOf(5L, 4L, 2L, 1L), selection.callIds(shown))
    }

    @Test fun pickingAllTakesEveryShownRowAndClearingLetsThemGo() {
        selection.start()
        selection.pickAll(shown)
        assertTrue(selection.allPicked(shown))
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), selection.callIds(shown))
        selection.clear()
        assertFalse(selection.allPicked(shown))
        assertTrue(selection.isActive)
    }

    @Test fun nothingShownIsNeverAllPicked() {
        selection.start()
        assertFalse(selection.allPicked(emptyList()))
    }

    @Test fun rowsNoLongerShownAreLetGo() {
        selection.start(mom)
        selection.toggle(work)
        selection.keepOnly(listOf(work, unknown))
        assertEquals(listOf(3L), selection.callIds(shown))
    }

    @Test fun stoppingLetsEverythingGo() {
        selection.start(mom)
        selection.stop()
        assertFalse(selection.isActive)
        assertEquals(0, selection.size)
    }
}
