package io.github.andreygladkov.inkchats

import io.github.andreygladkov.inkchats.proxy.ProxyText
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProxyTextTest {
    private val key = "0123456789abcdef0123456789abcdef"
    private val site = "6578616d706c652e636f6d"

    @Test
    fun `a link is found among other words and in every form`() {
        val links = listOf("tg://proxy?server=a.com&port=443&secret=$key", "https://t.me/proxy?server=a.com&port=443&secret=$key", "t.me/socks?server=a.com&port=1080")
        links.forEach { assertEquals(it, ProxyText.link("Держи прокси: $it\nработает")) }
        assertNull(ProxyText.link("a.com"))
        assertNull(ProxyText.link("https://t.me/durov"))
    }

    @Test
    fun `whole secrets of every kind pass`() {
        listOf(key, "dd$key", "ee$key$site", "ee$key$site".uppercase(), "7gEjRWeJq83vASNFZ4mrze9leGFtcGxlLmNvbQ").forEach { assertTrue(ProxyText.isWholeSecret(it), it) }
    }

    @Test
    fun `a secret copied in part does not`() {
        listOf("", "f9f3", key.drop(1), "e$key$site", key.drop(15) + site, "ee${key.dropLast(4)}").forEach { assertFalse(ProxyText.isWholeSecret(it), it) }
    }
}
