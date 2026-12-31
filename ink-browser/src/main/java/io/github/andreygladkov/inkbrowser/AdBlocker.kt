package io.github.andreygladkov.inkbrowser

import android.util.Log
import org.mozilla.geckoview.GeckoResult

/** Brings the ad blocker in or puts it away with [set], one change at a time, and ends with what was wanted last. */
class AdBlocker(private val set: (Boolean) -> GeckoResult<*>, private val onChanged: () -> Unit) {
    enum class State { OFF, LOADING, ON, FAILED }

    var state = State.OFF
        private set
    private var isWanted = false
    private var isBusy = false

    fun want(isOn: Boolean) {
        isWanted = isOn
        if (!isBusy) settle()
    }

    private fun settle() {
        val isOn = isWanted
        isBusy = true
        if (isOn) change(State.LOADING)
        set(isOn).accept({ finish(isOn, State.ON) }) { error ->
            Log.e("InkBrowser", "uBlock Origin is not changed", error)
            finish(isOn, State.FAILED)
        }
    }

    private fun finish(wasOn: Boolean, outcome: State) {
        isBusy = false
        if (wasOn != isWanted) settle() else change(if (wasOn) outcome else State.OFF)
    }

    private fun change(to: State) {
        if (state == to) return
        state = to
        onChanged()
    }
}
