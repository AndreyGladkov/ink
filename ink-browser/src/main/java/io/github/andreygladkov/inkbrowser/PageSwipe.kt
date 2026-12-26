package io.github.andreygladkov.inkbrowser

import kotlin.math.abs

/**
 * Tells a swipe up or down, which turns one page, from every other touch, which is the page's own: a tap, a sideways
 * drag, two fingers, and a drag over something that moves by itself, such as a map.
 */
class PageSwipe(private val slop: Float, private val minDistance: Float) {
    enum class Phase { PAGE, SWIPE }

    private var startX = 0f
    private var startY = 0f
    private var isPages = false

    var phase = Phase.PAGE
        private set

    fun down(x: Float, y: Float, canTurn: Boolean) {
        startX = x
        startY = y
        isPages = !canTurn
        phase = Phase.PAGE
    }

    /** The page takes the touch for itself; a swipe already begun goes on. */
    fun leaveToPage() {
        if (phase == Phase.PAGE) isPages = true
    }

    /** True once, when the touch turns out to be a swipe and is to be taken from the page. */
    fun move(x: Float, y: Float): Boolean {
        if (isPages || phase == Phase.SWIPE) return false
        val dx = abs(x - startX)
        val dy = abs(y - startY)
        if (maxOf(dx, dy) < slop) return false
        if (dx >= dy) {
            isPages = true
            return false
        }
        phase = Phase.SWIPE
        return true
    }

    /** The page to turn to: 1 for the next, -1 for the one before, 0 for a swipe taken back. */
    fun up(y: Float): Int {
        val moved = y - startY
        return if (phase != Phase.SWIPE || abs(moved) < minDistance) 0 else if (moved < 0) 1 else -1
    }
}
