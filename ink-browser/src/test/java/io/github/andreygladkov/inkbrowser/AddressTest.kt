package io.github.andreygladkov.inkbrowser

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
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
        ).forEach { (typed, opened) -> assertEquals(opened, Address.of(typed, SearchEngine.DUCKDUCKGO)) }
    }

    @Test
    fun `words go to the chosen search and addresses do not`() {
        assertEquals("https://yandex.ru/search/?text=a%26b", Address.of("a&b", SearchEngine.YANDEX))
        assertEquals("https://www.google.com/search?q=1+%2B+1", Address.of("1 + 1", SearchEngine.GOOGLE))
        assertEquals("https://example.com", Address.of("example.com", SearchEngine.GOOGLE))
    }

    @Test
    fun `the address for phones leads to the one for computers`() {
        mapOf(
            "https://m.vk.com/a?b=m.c.d" to "https://vk.com/a?b=m.c.d",
            "https://ru.m.wikipedia.org/wiki/A" to "https://ru.wikipedia.org/wiki/A",
            "http://mobile.example.co.uk" to "http://example.co.uk",
            "https://m.com/x" to "https://m.com/x",
            "https://example.com/m.html" to "https://example.com/m.html",
            "https://team.example.com" to "https://team.example.com",
        ).forEach { (phone, computer) -> assertEquals(computer, Address.ofDesktop(phone)) }
    }

    @Test
    fun `other apps may open web pages alone`() {
        listOf("https://example.com/a", "HTTP://192.168.1.1").forEach { assertTrue(Address.isWebPage(it), it) }
        listOf("file:///sdcard/a.html", "about:config", "view-source:https://example.com", "content://a/b", "javascript:alert(1)", "https:").forEach { assertFalse(Address.isWebPage(it), it) }
    }

    @Test
    fun `only a site typed without a scheme is looked for without https`() {
        assertEquals("http://example.com/a", Address.withoutHttps(" example.com/a "))
        listOf("https://example.com", "http://example.com", "192.168.1.1", "погода").forEach { assertNull(Address.withoutHttps(it)) }
    }

    @Test
    fun `a page is not secure over http or when the engine says so of its own site`() {
        assertTrue(Address.isInsecure("http://a.com/", null))
        assertTrue(Address.isInsecure("HTTP://a.com/", null))
        assertFalse(Address.isInsecure("https://a.com/", null))
        assertTrue(Address.isInsecure("https://a.com/", "a.com"))
        assertFalse(Address.isInsecure("https://a.com/", "b.com"))
        assertFalse(Address.isInsecure("about:blank", null))
    }
}
