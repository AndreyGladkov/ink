package io.github.andreygladkov.inktasks.ui

import android.os.Handler
import android.os.Looper

/** Keeps a ticked box on screen for a moment before [redraw] takes its row out of the list. */
class MarkPause(private val redraw: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val end = Runnable {
        isHolding = false
        redraw()
    }

    var isHolding = false
        private set

    fun hold() {
        isHolding = true
        main.postDelayed(end, SHOWN_MS)
    }

    fun cancel() = main.removeCallbacks(end)

    companion object {
        /** The e-ink panel needs about half a second to draw a change: a row taken away sooner vanishes before its mark is seen. */
        const val SHOWN_MS = 600L
    }
}
