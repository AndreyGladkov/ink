package io.github.andreygladkov.inkclock.stopwatch

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.TabularDigits
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkclock.R
import io.github.andreygladkov.inkclock.TabScreen
import java.time.Instant
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

/** The time ticks only while this tab is on screen; the notification shows a fixed start time instead. */
class StopwatchScreen(private val activity: Activity) : LinearLayout(activity), TabScreen {
    private val store = StopwatchStore.of(activity)
    private val padding = dp(PADDING_DP)
    private val elapsed = InkTextView(activity).apply {
        fittedScale = BIG_SCALE
        isBold = true
        gravity = Gravity.CENTER_HORIZONTAL
        maxLines = 1
    }
    /** Start, pause or resume, from the page row where the other tabs keep their main action. */
    val primaryAction = iconButton(activity, R.drawable.ic_play, "")

    private val lapAction = iconButton(activity, R.drawable.ic_lap, activity.getString(R.string.lap)).apply {
        setOnClickListener { StopwatchActions.lap(activity); show() }
    }
    private val resetAction = iconButton(activity, InkR.drawable.ic_close, activity.getString(R.string.reset)).apply {
        setOnClickListener { StopwatchActions.reset(activity); show() }
    }
    private var deskClockAction: View? = null

    /** Its page row is the tab's page row, so the page buttons share the row with the actions. */
    val laps = InkPagedList(activity)
    private var shownLaps: List<Long>? = null
    private var shown = Stopwatch()
    private val tick = Runnable { showElapsed() }

    init {
        orientation = VERTICAL
        addView(elapsed, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = padding })
        addView(laps, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = padding })
    }

    override fun endActions(deskClock: View): List<View> {
        deskClockAction = deskClock
        return listOf(deskClock, lapAction, resetAction)
    }

    override fun onResume() = show()

    override fun onPause() {
        removeCallbacks(tick)
    }

    private fun show() {
        val stopwatch = store.stopwatch()
        shown = stopwatch
        val isPaused = !stopwatch.isIdle && !stopwatch.isRunning
        lapAction.visibility = if (stopwatch.isRunning) VISIBLE else GONE
        resetAction.visibility = if (isPaused) VISIBLE else GONE
        deskClockAction?.visibility = if (stopwatch.isIdle) VISIBLE else GONE
        when {
            stopwatch.isIdle -> bindIcon(R.drawable.ic_play, R.string.start) { StopwatchActions.start(activity) }
            stopwatch.isRunning -> bindIcon(R.drawable.ic_pause, R.string.pause) { StopwatchActions.pause(activity) }
            else -> bindIcon(R.drawable.ic_play, R.string.resume) { StopwatchActions.start(activity) }
        }
        showLaps(stopwatch)
        showElapsed()
    }

    private fun showElapsed() {
        removeCallbacks(tick)
        elapsed.text = TabularDigits.apply(StopwatchLabels.elapsed(shown.elapsed(now()), hundredths = true))
        if (shown.isRunning) postDelayed(tick, TICK_MS)
    }

    private fun bindIcon(icon: Int, description: Int, action: () -> Unit) {
        primaryAction.icon = icon
        primaryAction.contentDescription = activity.getString(description)
        primaryAction.setOnClickListener {
            action()
            show()
        }
    }

    private fun showLaps(stopwatch: Stopwatch) {
        if (stopwatch.laps == shownLaps) return
        shownLaps = stopwatch.laps
        val lengths = stopwatch.lapLengths()
        laps.setAdapter(object : InkPagedList.Adapter {
            override val count get() = lengths.size
            override fun itemId(position: Int) = (lengths.size - position).toLong()
            override fun createView(position: Int) = lapRow(lengths.size - position, lengths[lengths.size - 1 - position], stopwatch.laps[lengths.size - 1 - position])
        })
    }

    private fun lapRow(number: Int, length: Long, total: Long) = LinearLayout(activity).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(padding, dp(InkPagedList.ROW_PADDING_DP), padding, dp(InkPagedList.ROW_PADDING_DP))
        addView(lapCell(activity.getString(R.string.lap_number, number), 1f).apply { setPadding(0, 0, padding / 2, 0) }, lapColumn(LAP_NUMBER_WEIGHT))
        addView(lapCell(TabularDigits.apply(StopwatchLabels.elapsed(length, hundredths = true)), 1f).apply { isBold = true }, lapColumn(LAP_TIME_WEIGHT))
        addView(lapCell(TabularDigits.apply(StopwatchLabels.elapsed(total, hundredths = true)), InkStyle.SECONDARY_SCALE).apply { gravity = Gravity.END },
            lapColumn(LAP_TIME_WEIGHT))
    }

    private fun lapCell(shown: CharSequence, scale: Float) = InkTextView(activity).apply {
        text = shown
        maxLines = 1
        fittedScale = scale
    }

    private fun lapColumn(weight: Float) = LayoutParams(0, LayoutParams.WRAP_CONTENT, weight)

    private fun now() = Instant.now().toEpochMilli()

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val BIG_SCALE = 3f
        const val LAP_NUMBER_WEIGHT = 0.9f
        const val LAP_TIME_WEIGHT = 1.1f
        const val PADDING_DP = 16f
        /** An e-ink panel shows far fewer frames than a hundredth a second, so the hundredths are sampled at about its pace. */
        const val TICK_MS = 50L
    }
}
