package io.github.andreygladkov.ink.ui

import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ru-rRU-w366dp-h732dp-360dpi")
class PhoneNumbersTest {
    private val numbers = PhoneNumbers(ApplicationProvider.getApplicationContext())

    @Test fun plainDigitsAreSpacedOutForReading() {
        val shown = numbers.display("+79007009001")
        assertEquals("+79007009001", shown.filter { it == '+' || it.isDigit() })
        assertEquals("+7 900 700-90-01", shown)
    }

    @Test fun writtenOutShortAndLetterAddressesStayAsTheyAre() {
        listOf("+7 (701) 111 22 33", "900", "*100#", "Kaspi", "").forEach { assertEquals(it, numbers.display(it)) }
    }
}
