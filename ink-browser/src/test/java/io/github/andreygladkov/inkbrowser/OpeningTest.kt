package io.github.andreygladkov.inkbrowser

import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.WebRequestError.ERROR_NET_TIMEOUT
import org.mozilla.geckoview.WebRequestError.ERROR_UNKNOWN_HOST
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class OpeningTest {
    private val opening = Opening()

    @Test
    fun `the page on the screen changing its own address does not hide the one awaited`() {
        opening.begin("https://b.com/")
        assertFalse(opening.arrive("https://a.com/#2", "https://a.com/"))
        assertEquals("https://b.com/" to true, opening.url to opening.isAwaited)
        assertTrue(opening.arrive("https://c.com/", "https://a.com/"))
        assertFalse(opening.isAwaited)
        assertEquals("https://b.com/", opening.url)
        opening.end()
        assertNull(opening.url)
    }

    @Test
    fun `a site typed is tried over http once and then again from https`() {
        opening.begin("https://a.com/")
        assertEquals("http://a.com", opening.fail("https://a.com/", ERROR_NET_TIMEOUT, "http://a.com"))
        assertNull(opening.failure)
        opening.begin("http://a.com/")
        assertNull(opening.fail("http://a.com/", ERROR_UNKNOWN_HOST, null))
        assertEquals(Failure("https://a.com/", ERROR_UNKNOWN_HOST, "http://a.com"), opening.failure)
    }

    @Test
    fun `another link tapped meanwhile fails under its own address`() {
        opening.begin("https://a.com/")
        opening.fail("https://a.com/", ERROR_NET_TIMEOUT, "http://a.com")
        opening.begin("https://b.com/")
        opening.fail("https://b.com/", ERROR_NET_TIMEOUT, null)
        assertEquals(Failure("https://b.com/", ERROR_NET_TIMEOUT), opening.failure)
    }

    @Test
    fun `http is not tried for another site or a wrong name`() {
        assertNull(opening.fail("https://b.com/", ERROR_NET_TIMEOUT, "http://a.com"))
        assertNull(opening.fail("https://a.com/", ERROR_UNKNOWN_HOST, "http://a.com"))
    }

    @Test
    fun `stopping leaves words only where there is no page to stay on`() {
        opening.begin("https://b.com/")
        opening.stop(leftWithout = null)
        assertNull(opening.failure)
        opening.begin("https://b.com/")
        opening.stop(leftWithout = "https://b.com/")
        assertEquals(R.string.failed_stopped, opening.failure?.reason)
        opening.begin("https://b.com/")
        assertNull(opening.failure)
    }
}
