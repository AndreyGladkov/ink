package io.github.andreygladkov.inkclock

import android.view.View

interface TabScreen {
    fun onResume() {}
    fun onPause() {}

    /** The end of the page row; a screen may hide [deskClock] while one of its own actions stands there instead. */
    fun endActions(deskClock: View): List<View> = listOf(deskClock)
}
