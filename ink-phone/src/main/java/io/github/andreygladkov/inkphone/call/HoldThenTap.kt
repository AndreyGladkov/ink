package io.github.andreygladkov.inkphone.call

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import io.github.andreygladkov.ink.haptics.Haptics
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.inkphone.R

internal const val HOLD_TO_ARM_MS = 1000L
internal const val ARMED_MS = 5000L
internal const val HINT_MS = 3000L

@SuppressLint("ClickableViewAccessibility")
fun InkButton.holdThenTap(action: () -> Unit) {
    val label = text
    var armed = false
    var touchArmed = false
    val reset = Runnable {
        armed = false
        isSelected = false
        text = label
    }
    val hold = Runnable {
        touchArmed = true
        performLongClick()
    }
    fun release() {
        removeCallbacks(hold)
        isPressed = false
    }
    isHapticFeedbackEnabled = false
    accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    setOnLongClickListener {
        armed = true
        isSelected = true
        setText(R.string.call_tap_again)
        Haptics.of(context).perform(hapticChannel)
        removeCallbacks(reset)
        postDelayed(reset, ARMED_MS)
        true
    }
    setOnClickListener {
        removeCallbacks(reset)
        if (armed) {
            reset.run()
            action()
        } else {
            setText(R.string.call_hold_to_confirm)
            postDelayed(reset, HINT_MS)
        }
    }
    setOnTouchListener { _, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchArmed = false
                isPressed = true
                postDelayed(hold, HOLD_TO_ARM_MS)
            }
            MotionEvent.ACTION_MOVE -> if (isPressed && !isInside(event)) release()
            MotionEvent.ACTION_UP -> {
                val tapped = isPressed && !touchArmed
                release()
                if (tapped) performClick()
            }
            MotionEvent.ACTION_CANCEL -> release()
        }
        true
    }
}

private fun InkButton.isInside(event: MotionEvent) = event.x in 0f..width.toFloat() && event.y in 0f..height.toFloat()
