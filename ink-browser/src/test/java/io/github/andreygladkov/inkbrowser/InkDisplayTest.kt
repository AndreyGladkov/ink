package io.github.andreygladkov.inkbrowser

import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class InkDisplayTest {
    private val display = InkDisplay(ApplicationProvider.getApplicationContext())

    @Test
    fun `a site keeps its colors with its subdomains until it is turned back`() {
        display.setOwnColors("https://www.Example.com/shop?id=1", true)
        assertTrue(display.hasOwnColors("https://example.com/") && display.hasOwnColors("http://maps.example.com/x"))
        assertFalse(display.hasOwnColors("https://notexample.com/") || display.hasOwnColors("about:blank"))
        assertEquals("""{"display":{"enabled":true,"excluded":["example.com"]}}""", display.message().toString())
        display.setOwnColors("https://maps.example.com/", false)
        assertFalse(display.hasOwnColors("https://example.com/"))
    }

    @Test
    fun `a site of other letters is told as the extension sees it`() {
        display.setOwnColors("https://президент.рф/news", true)
        assertTrue(display.hasOwnColors("https://президент.рф/"))
        assertEquals("""{"display":{"enabled":true,"excluded":["xn--d1abbgf6aiiy.xn--p1ai"]}}""", display.message().toString())
    }

    @Test
    fun `it is on until turned off`() {
        assertTrue(display.isOn)
        display.isOn = false
        assertEquals("""{"display":{"enabled":false,"excluded":[]}}""", display.message().toString())
    }
}
