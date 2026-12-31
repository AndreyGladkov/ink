package io.github.andreygladkov.inkbrowser

import io.github.andreygladkov.inkbrowser.tabs.Tabs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class TabsTest {
    private val tabs = Tabs()

    private fun open(url: String) = tabs.openBlank().also { it.url = url }

    @Test
    fun `there is always a tab to type into and never two blank ones`() {
        assertTrue(tabs.current.isBlank)
        assertSame(tabs.current, tabs.openBlank())
        val page = open("https://a.com")
        assertTrue(tabs.openBlank() !== page)
        tabs.all.toList().forEach(tabs::close)
        assertTrue(tabs.current.isBlank && tabs.all.size == 1)
    }

    @Test
    fun `a tab opened by a page stands next to it and leads back to it`() {
        val first = open("https://a.com")
        val last = open("https://b.com")
        tabs.select(first)
        val opened = tabs.openFrom(first, "https://a.com/more")
        assertEquals(listOf(first, opened, last), tabs.all)
        tabs.close(opened)
        assertSame(first, tabs.current)
    }

    @Test
    fun `closing the current tab leads to its neighbour and closing another leaves it`() {
        val (a, b, c) = listOf("https://a.com", "https://b.com", "https://c.com").map(::open)
        tabs.select(b)
        tabs.close(a)
        assertSame(b, tabs.current)
        tabs.close(b)
        assertSame(c, tabs.current)
    }

    @Test
    fun `tabs come back as they were, without the blank ones`() {
        val first = open("https://a.com").apply {
            title = "А «quoted»"
            state = """{"scroll":5}"""
        }
        tabs.openFrom(first, "https://b.com")
        tabs.select(first)
        val back = Tabs.fromJson(tabs.toJson())
        assertEquals(listOf("https://a.com" to "А «quoted»", "https://b.com" to ""), back.all.map { it.url to it.title })
        assertEquals("""{"scroll":5}""", back.current.state)
        assertEquals(first.id, back.all.last().openerId)
        assertTrue(back.openBlank().id !in back.all.dropLast(1).map { it.id })
    }

    @Test
    fun `nothing is kept of a private tab nor of those it opens`() {
        val page = open("https://a.com")
        val secret = tabs.openBlank(isPrivate = true).apply { url = "https://secret.com" }
        assertTrue(tabs.openFrom(secret, "https://secret.com/2").isPrivate)
        val kept = tabs.toJson()
        assertTrue("secret" !in kept)
        assertEquals(page.url, Tabs.fromJson(kept).current.url)
    }

    @Test
    fun `a blank tab gives way to one of the other kind`() {
        val blank = tabs.openBlank(isPrivate = true)
        assertTrue(blank.isPrivate && tabs.all == listOf(blank))
        assertTrue(!tabs.openBlank().isPrivate && tabs.all.size == 1)
    }

    @Test
    fun `the site for computers stays with the tab`() {
        open("https://a.com").isDesktop = true
        assertTrue(tabs.openFrom(tabs.current, "https://a.com/2").isDesktop)
        assertTrue(Tabs.fromJson(tabs.toJson()).all.all { it.isDesktop })
    }

    @Test
    fun `a window a page writes into is no blank tab and is not kept`() {
        val opener = tabs.openBlank(isPrivate = true).apply { url = "https://a.com" }
        val window = tabs.openFrom(opener, "")
        tabs.openBlank()
        assertTrue(window in tabs.all && !window.isBlank)
        assertTrue("about:blank" !in tabs.apply { openFrom(open("https://b.com"), "") }.toJson())
    }

    @Test
    fun `a spoiled file gives an empty start`() = listOf("", "{}", "[1", """{"tabs":[{"id":1}]}""").forEach { assertTrue(Tabs.fromJson(it).current.isBlank) }

    @Test
    fun `a closed tab comes back next to the one it was opened from`() {
        val first = open("https://a.com")
        val opened = tabs.openFrom(first, "https://a.com/more").apply { title = "More" }
        val last = open("https://b.com")
        tabs.keepClosed(opened)
        tabs.close(opened)
        assertEquals(listOf(opened), tabs.closed)
        tabs.reopen(opened)
        assertEquals(listOf(first, opened, last), tabs.all)
        assertSame(opened, tabs.current)
        assertTrue(tabs.closed.isEmpty())
    }

    @Test
    fun `the last tab closed takes the place of the blank one left after it`() {
        val only = open("https://a.com")
        tabs.keepClosed(only)
        tabs.close(only)
        assertTrue(tabs.current.isBlank)
        tabs.reopen(only)
        assertEquals(listOf(only), tabs.all)
    }

    @Test
    fun `closed tabs are kept without the private and the oldest ones`() {
        val secret = tabs.openBlank(isPrivate = true).apply { url = "https://secret.com" }
        tabs.keepClosed(secret)
        assertTrue(tabs.closed.isEmpty())
        (1..12).forEach { n -> open("https://$n.com").also(tabs::keepClosed).also(tabs::close) }
        val back = Tabs.fromJson(tabs.toJson())
        assertEquals((12 downTo 3).map { "https://$it.com" }, back.closed.map { it.url })
        assertTrue(back.openBlank().id !in back.closed.map { it.id })
        back.forgetClosed { it.url == "https://5.com" }
        assertEquals(9, back.closed.size)
        back.forgetClosed()
        assertTrue(back.closed.isEmpty())
    }
}
