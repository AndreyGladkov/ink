package io.github.andreygladkov.inkbrowser

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AddressTest {
    @Test
    fun `an address opens as it is, a site gets https and the rest is searched for`() {
        mapOf(
            "https://example.com/a b" to "https://duckduckgo.com/?q=https%3A%2F%2Fexample.com%2Fa+b",
            "http://example.com" to "http://example.com",
            "about:support" to "about:support",
            " example.com " to "https://example.com",
            "ru.wikipedia.org/wiki/Чай" to "https://ru.wikipedia.org/wiki/Чай",
            "почта.рф" to "https://почта.рф",
            "localhost:8080" to "http://localhost:8080",
            "192.168.1.1" to "http://192.168.1.1",
            "погода" to "https://duckduckgo.com/?q=%D0%BF%D0%BE%D0%B3%D0%BE%D0%B4%D0%B0",
            "что такое e.g." to "https://duckduckgo.com/?q=%D1%87%D1%82%D0%BE+%D1%82%D0%B0%D0%BA%D0%BE%D0%B5+e.g.",
            "3.14" to "https://duckduckgo.com/?q=3.14",
        ).forEach { (typed, opened) -> assertEquals(opened, Address.of(typed)) }
    }

    @Test
    fun `only a site typed without a scheme is looked for without https`() {
        assertEquals("http://example.com/a", Address.withoutHttps(" example.com/a "))
        listOf("https://example.com", "http://example.com", "192.168.1.1", "погода").forEach { assertNull(Address.withoutHttps(it)) }
    }
}
