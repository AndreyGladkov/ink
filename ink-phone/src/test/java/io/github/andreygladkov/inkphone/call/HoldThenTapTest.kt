package io.github.andreygladkov.inkphone.call

import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.os.VibratorManager
import android.view.MotionEvent
import android.view.View
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.inkphone.R
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class HoldThenTapTest {
    private lateinit var activity: Activity
    private lateinit var button: InkButton
    private var runs = 0

    @Before fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        button = InkButton(activity).apply {
            setText(R.string.call_answer)
            holdThenTap { runs++ }
        }
        activity.setContentView(button)
        button.measure(SIZE, SIZE)
        button.layout(0, 0, SIZE, SIZE)
    }

    @Test fun tapAloneOnlyAsksToHold() {
        tap()
        assertEquals(0, runs)
        assertEquals(activity.getString(R.string.call_hold_to_confirm), button.text.toString())
        advance(HINT_MS)
        assertEquals(activity.getString(R.string.call_answer), button.text.toString())
    }

    @Test fun holdArmsWithoutRunningAndTapRuns() {
        hold()
        assertEquals(0, runs)
        assertTrue(button.isSelected)
        assertEquals(activity.getString(R.string.call_tap_again), button.text.toString())
        tap()
        assertEquals(1, runs)
    }

    @Test fun firingDisarmsTheButton() {
        hold()
        tap()
        assertFalse(button.isSelected)
        assertEquals(activity.getString(R.string.call_answer), button.text.toString())
        tap()
        assertEquals(1, runs)
    }

    @Test fun touchAloneDoesNotVibrate() {
        touch(MotionEvent.ACTION_DOWN)
        assertFalse(shadowOf(activity.getSystemService(VibratorManager::class.java).defaultVibrator).isVibrating)
    }

    @Test fun screenReaderHearsTheHint() {
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, button.accessibilityLiveRegion)
    }

    @Test fun shortHoldDoesNotArm() {
        touch(MotionEvent.ACTION_DOWN)
        advance(HOLD_TO_ARM_MS - 100)
        touch(MotionEvent.ACTION_UP)
        advance(HOLD_TO_ARM_MS)
        assertFalse(button.isSelected)
        tap()
        assertEquals(0, runs)
    }

    @Test fun armingExpires() {
        hold()
        advance(ARMED_MS)
        assertFalse(button.isSelected)
        assertEquals(activity.getString(R.string.call_answer), button.text.toString())
        tap()
        assertEquals(0, runs)
    }

    @Test fun slidingOffCancelsTheHold() {
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_MOVE, x = SIZE * 2f)
        advance(HOLD_TO_ARM_MS)
        touch(MotionEvent.ACTION_UP, x = SIZE * 2f)
        assertFalse(button.isSelected)
        assertEquals(activity.getString(R.string.call_answer), button.text.toString())
    }

    @Test fun accessibilityLongPressThenClickRuns() {
        button.performLongClick()
        button.performClick()
        assertEquals(1, runs)
    }

    private fun hold() {
        touch(MotionEvent.ACTION_DOWN)
        advance(HOLD_TO_ARM_MS)
        touch(MotionEvent.ACTION_UP)
    }

    private fun tap() {
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_UP)
    }

    private fun touch(action: Int, x: Float = SIZE / 2f) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, x, SIZE / 2f, 0)
        button.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun advance(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private companion object {
        const val SIZE = 200
    }
}
