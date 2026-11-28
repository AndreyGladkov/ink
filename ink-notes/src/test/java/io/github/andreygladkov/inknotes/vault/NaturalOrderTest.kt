package io.github.andreygladkov.inknotes.vault

import kotlin.test.Test
import kotlin.test.assertEquals

class NaturalOrderTest {
    private fun sorted(vararg names: String) = names.sortedWith(NaturalOrder())

    @Test fun numbersAreComparedByValue() {
        assertEquals(listOf("Глава 2", "Глава 10", "Глава 21"), sorted("Глава 10", "Глава 21", "Глава 2"))
    }

    @Test fun caseDoesNotDecideTheOrder() {
        assertEquals(listOf("apple", "Banana", "cherry"), sorted("cherry", "Banana", "apple"))
    }

    @Test fun leadingZerosDoNotChangeTheValue() {
        assertEquals(listOf("1 a", "02 b", "10 c"), sorted("10 c", "02 b", "1 a"))
    }

    @Test fun digitsOfOtherScriptsCountByValue() {
        assertEquals(listOf("第9回", "第１０回", "第11回"), sorted("第11回", "第１０回", "第9回"))
    }

    @Test fun datesInNamesKeepCalendarOrder() {
        assertEquals(listOf("2026-02-09", "2026-02-10", "2026-11-01"), sorted("2026-11-01", "2026-02-10", "2026-02-09"))
    }
}
