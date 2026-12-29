package io.github.andreygladkov.inkbrowser

import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkbrowser.places.Places
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PlacesTest {
    private val places = Places(ApplicationProvider.getApplicationContext(), name = null)

    @After
    fun close() = places.close()

    @Test
    fun `a page visited again moves to the top and is kept once`() {
        places.visit("https://a.com", 1)
        places.visit("https://b.com", 2)
        places.visit("https://a.com", 3)
        places.name("https://a.com", "А")
        assertEquals(listOf("https://a.com" to "А", "https://b.com" to ""), places.history().map { it.url to it.title })
    }

    @Test
    fun `clearing the history leaves the bookmarks and their titles`() {
        places.visit("https://a.com", 1)
        places.visit("https://b.com", 2)
        places.bookmark("https://a.com", "А", 3)
        places.clearHistory()
        assertTrue(places.history().isEmpty())
        assertEquals(listOf("А"), places.bookmarks().map { it.title })
        assertTrue(places.isBookmarked("https://a.com"))
        places.removeBookmark("https://a.com")
        assertFalse(places.isBookmarked("https://a.com"))
    }

    @Test
    fun `a removed bookmark stays in the history and a removed visit in the bookmarks`() {
        places.visit("https://a.com", 1)
        places.bookmark("https://a.com", "А", 2)
        places.removeVisit("https://a.com")
        assertEquals(1, places.bookmarks().size)
        places.visit("https://a.com", 3)
        places.removeBookmark("https://a.com")
        assertEquals(listOf("А"), places.history().map { it.title })
    }

    @Test
    fun `a title or an address of any length does not make the history unreadable`() {
        places.visit("https://a.com", 1)
        places.name("https://a.com", "a".repeat(3_000_000))
        places.visit("https://b.com/" + "b".repeat(3_000_000), 2)
        assertEquals(listOf(500), places.history().map { it.title.length })
    }

    @Test
    fun `the oldest visits are forgotten`() {
        (1L..1003L).forEach { places.visit("https://a.com/$it", it) }
        assertEquals(1000, places.history().size)
        assertEquals("https://a.com/4", places.history().last().url)
    }
}
