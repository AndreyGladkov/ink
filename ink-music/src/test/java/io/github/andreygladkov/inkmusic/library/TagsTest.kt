package io.github.andreygladkov.inkmusic.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TagsTest {
    @Test fun aSiteSignatureIsCutFromEitherEnd() {
        assertEquals("Король И Шут", Tags.clean("Король И Шут [drivemusic.me]"))
        assertEquals("Кино", Tags.clean("(www.Muzmo.ru) Кино"))
        assertEquals("Группа крови", Tags.clean("  Группа крови  "))
        assertEquals("Live [2004]", Tags.clean("Live [2004]"))
        assertEquals("Mr. Big", Tags.clean("Mr. Big"))
        assertNull(Tags.clean("[zaycev.net]"))
        assertNull(Tags.clean("drivemusic.me"))
        assertEquals("Mr.Big", Tags.clean("Mr.Big"))
        assertNull(Tags.clean("   "))
    }

    @Test fun numbersAreReadFromTheirStart() {
        assertEquals(3, Tags.leadingNumber("3/12"))
        assertEquals(7, Tags.leadingNumber(" 07 "))
        assertNull(Tags.leadingNumber("A1"))
    }
}
