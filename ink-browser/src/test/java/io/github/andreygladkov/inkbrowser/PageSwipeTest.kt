package io.github.andreygladkov.inkbrowser

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PageSwipeTest {
    private val swipe = PageSwipe(slop = 10f, minDistance = 40f)

    private fun drag(dx: Float, dy: Float, canTurn: Boolean = true): Int {
        swipe.down(100f, 100f, canTurn)
        swipe.move(100f + dx / 2, 100f + dy / 2)
        swipe.move(100f + dx, 100f + dy)
        return swipe.up(100f + dy)
    }

    @Test
    fun `a swipe up turns to the next page and one down to the page before`() = assertEquals(listOf(1, -1), listOf(drag(5f, -200f), drag(5f, 200f)))

    @Test
    fun `a sideways drag, a small one and one on a zoomed page turn nothing`() =
        assertEquals(listOf(0, 0, 0), listOf(drag(200f, 60f), drag(0f, 30f), drag(0f, -200f, canTurn = false)))

    @Test
    fun `the touch is taken from the page once`() {
        swipe.down(0f, 0f, canTurn = true)
        assertFalse(swipe.move(0f, 5f))
        assertTrue(swipe.move(0f, 20f))
        assertFalse(swipe.move(0f, 60f))
    }

    @Test
    fun `what moves by itself keeps the touch unless the swipe has begun`() {
        swipe.down(0f, 0f, canTurn = true)
        swipe.leaveToPage()
        assertFalse(swipe.move(0f, -200f))
        assertEquals(0, swipe.up(-200f))
        swipe.down(0f, 0f, canTurn = true)
        swipe.move(0f, -20f)
        swipe.leaveToPage()
        assertEquals(1, swipe.up(-200f))
    }

    @Test
    fun `a swipe taken back turns nothing`() {
        swipe.down(0f, 0f, canTurn = true)
        swipe.move(0f, -100f)
        assertEquals(0, swipe.up(-10f))
    }
}
