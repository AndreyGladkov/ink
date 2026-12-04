package io.github.andreygladkov.inkphone.call

import android.view.MotionEvent

internal const val SETTLE_MS = 500L

enum class TouchVerdict { PASS, DROP, CANCEL }

class PocketGuard {
    private var covered = false
    private var settledAt = Long.MIN_VALUE
    private var gesture = Gesture.NONE

    fun onProximity(distance: Float, maximumRange: Float) {
        covered = distance < maximumRange
    }

    fun onSensorStopped() {
        covered = false
    }

    fun settleFrom(uptimeMillis: Long) {
        settledAt = uptimeMillis + SETTLE_MS
    }

    fun verdict(action: Int, eventTime: Long, guarding: Boolean): TouchVerdict {
        if (action == MotionEvent.ACTION_DOWN) gesture = if (guarding && (covered || eventTime < settledAt)) Gesture.BLOCKED else Gesture.PASSING
        val verdict = when {
            gesture == Gesture.BLOCKED -> TouchVerdict.DROP
            gesture == Gesture.PASSING && guarding && covered -> {
                gesture = Gesture.BLOCKED
                TouchVerdict.CANCEL
            }
            else -> TouchVerdict.PASS
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) gesture = Gesture.NONE
        return verdict
    }

    private enum class Gesture { NONE, PASSING, BLOCKED }
}
