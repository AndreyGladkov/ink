package io.github.andreygladkov.inkphone.call

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CallerNamesTest {
    private val contacts = mutableMapOf("87011234567" to "Мама", "+77011234567" to "Мама")
    private val asked = mutableListOf<String>()
    private val background = mutableListOf<() -> Unit>()
    private var found = 0
    private val names = CallerNames(
        resolve = { asked += it; contacts[it] },
        inBackground = { background += it },
        onMain = { it() },
        found = { found++ },
    )

    private fun finishLookups() {
        background.toList().also { background.clear() }.forEach { it() }
    }

    @Test fun aNumberIsLookedUpOnceAndItsNameShownWhenFound() {
        names.lookUp("87011234567")
        names.lookUp("87011234567")
        assertNull(names["87011234567"])
        finishLookups()
        assertEquals("Мама", names["87011234567"])
        assertEquals(listOf("87011234567"), asked)
        assertEquals(1, found)
    }

    @Test fun aNumberTheCallChangesToIsLookedUpToo() {
        names.lookUp("87011234567")
        finishLookups()
        names.lookUp("+77011234567")
        finishLookups()
        assertEquals("Мама", names["+77011234567"])
        assertEquals(listOf("87011234567", "+77011234567"), asked)
    }

    @Test fun anUnknownNumberIsNotAskedAgainOnEveryChangeOfTheCall() {
        repeat(3) {
            names.lookUp("+77020000000")
            finishLookups()
        }
        assertNull(names["+77020000000"])
        assertEquals(listOf("+77020000000"), asked)
        assertEquals(0, found)
    }

    @Test fun aBlankNameOrAFailedLookupLeavesTheNumber() {
        val failing = CallerNames({ if (it == "1") "  " else error("provider died") }, { it() }, { it() }, { found++ })
        failing.lookUp("1")
        failing.lookUp("2")
        assertNull(failing["1"])
        assertNull(failing["2"])
        assertEquals(0, found)
    }

    @Test fun aNameFoundAfterTheCallsEndedIsDropped() {
        names.lookUp("87011234567")
        names.clear()
        finishLookups()
        assertNull(names["87011234567"])
        assertEquals(0, found)
    }

    @Test fun afterTheCallsEndANumberIsLookedUpAgain() {
        names.lookUp("+77020000000")
        finishLookups()
        names.clear()
        contacts["+77020000000"] = "Новый контакт"
        names.lookUp("+77020000000")
        finishLookups()
        assertEquals("Новый контакт", names["+77020000000"])
    }
}
