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
    fun `a spoiled file gives an empty start`() = listOf("", "{}", "[1", """{"tabs":[{"id":1}]}""").forEach { assertTrue(Tabs.fromJson(it).current.isBlank) }
}
