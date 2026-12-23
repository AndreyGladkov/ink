package io.github.andreygladkov.inkclock.timer

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.DigitEntry
import io.github.andreygladkov.ink.ui.DigitField
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkButtonRow
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.TabularDigits
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkclock.R
import io.github.andreygladkov.inkclock.TabScreen
import io.github.andreygladkov.inkclock.alarm.AlarmLabels
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class TimerScreen(private val activity: Activity) : LinearLayout(activity), TabScreen {
    private val labels = TimerLabels(activity)
    private val store = TimerStore.of(activity)
    private val gap = dp(GAP_DP)
    private var entry = DigitEntry("", ENTRY_DIGITS)

    private val entryView = DigitField(activity, onKey = { entry = entry.type(it); showEntry() }, onErase = { entry = entry.erase(); showEntry() }).apply {
        bigText()
        onDone = { start(entryMs()) }
    }
    private val quickStarts = LinearLayout(activity).apply { orientation = VERTICAL }
    private val setup = LinearLayout(activity).apply {
        orientation = VERTICAL
        addView(entryView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(PADDING_DP)
        })
        addView(View(activity), LayoutParams(0, 0, 1f))
        addView(quickStarts, wide())
    }

    /** Start, pause or resume, from the page row where the other tabs keep their main action; before a start shown only once a time is typed. */
    val primaryAction = iconButton(activity, R.drawable.ic_play, activity.getString(R.string.start))

    private val resetAction = iconButton(activity, InkR.drawable.ic_close, activity.getString(R.string.reset)).apply {
        setOnClickListener { TimerActions.reset(activity); show() }
    }
    private var deskClockAction: View? = null

    private val remaining = big()
    private val until = InkTextView(activity).apply { gravity = Gravity.CENTER_HORIZONTAL }
    private val running = LinearLayout(activity).apply {
        orientation = VERTICAL
        addView(remaining, wide().apply { topMargin = dp(PADDING_DP) })
        addView(until, wide().apply { topMargin = gap })
        addView(View(activity), LayoutParams(0, 0, 1f))
        addView(InkButton(activity).apply {
            setText(R.string.add_minute)
            setOnClickListener { TimerActions.addMinute(activity); show() }
        }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
    }
    private val tick = Runnable { show() }

    init {
        orientation = VERTICAL
        val padding = dp(PADDING_DP)
        setPadding(padding, 0, padding, padding)
        addView(setup, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(running, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        showEntry()
    }

    override fun endActions(deskClock: View): List<View> {
        deskClockAction = deskClock
        return listOf(deskClock, resetAction)
    }

    override fun onResume() = show()

    override fun onPause() {
        removeCallbacks(tick)
        entryView.hideKeyboard()
    }

    private fun show() {
        removeCallbacks(tick)
        val timer = store.timer()
        setup.visibility = if (timer == Timer.Idle) VISIBLE else GONE
        showStart()
        running.visibility = if (timer == Timer.Idle) GONE else VISIBLE
        resetAction.visibility = if (timer == Timer.Idle) GONE else VISIBLE
        deskClockAction?.visibility = if (timer == Timer.Idle) VISIBLE else GONE
        when (timer) {
            Timer.Idle -> {
                bindPrimary(R.drawable.ic_play, R.string.start) { start(entryMs()) }
                showQuickStarts()
            }
            is Timer.Running -> {
                val left = timer.remaining(now())
                remaining.text = TabularDigits.apply(labels.countdown(left))
                until.text = withLabel(timer.label, activity.getString(R.string.timer_until,
                    AlarmLabels(activity).time(Instant.ofEpochMilli(timer.endsAt).atZone(ZoneId.systemDefault()))))
                bindPrimary(R.drawable.ic_pause, R.string.pause) { TimerActions.pause(activity); show() }
                postDelayed(tick, TimerLabels.untilChange(left))
            }
            is Timer.Paused -> {
                remaining.text = TabularDigits.apply(labels.countdown(timer.remainingMs))
                until.text = withLabel(timer.label, activity.getString(R.string.timer_on_pause))
                bindPrimary(R.drawable.ic_play, R.string.resume) { TimerActions.resume(activity); show() }
            }
        }
    }

    private fun bindPrimary(icon: Int, description: Int, action: () -> Unit) {
        primaryAction.icon = icon
        primaryAction.contentDescription = activity.getString(description)
        primaryAction.setOnClickListener { action() }
    }

    private fun withLabel(label: String, status: String) = listOf(label, status).filter { it.isNotBlank() }.joinToString(" · ")

    private fun showEntry() {
        val (hours, minutes, seconds) = entry.groups()
        entryView.text = TabularDigits.apply(activity.getString(R.string.timer_entry, hours, minutes, seconds))
        showStart()
    }

    private fun showStart() {
        primaryAction.visibility = if (store.timer() != Timer.Idle || entryMs() > 0) VISIBLE else INVISIBLE
    }

    private fun showQuickStarts() {
        quickStarts.removeAllViews()
        listOf(store.recent(), TimerStore.PRESETS).filter { it.isNotEmpty() }.forEach { durations ->
            quickStarts.addView(durationRow(durations), wide().apply { topMargin = gap })
        }
    }

    private fun durationRow(durations: List<Long>) = InkButtonRow(activity, gap, InkStyle.SECONDARY_SCALE, isDivided = true, minLabelScale = MIN_DURATION_SCALE).apply {
        durations.forEach { duration ->
            addButton(InkButton(activity).apply {
                text = labels.duration(duration)
                isBordered = false
                setPadding(0, paddingTop, 0, paddingBottom)
                setOnClickListener { start(duration) }
            })
        }
    }

    private fun start(durationMs: Long) {
        if (durationMs <= 0) return
        entryView.hideKeyboard()
        TimerActions.start(activity, durationMs)
        entry = DigitEntry("", ENTRY_DIGITS)
        showEntry()
        show()
    }

    private fun entryMs(): Long {
        val (hours, minutes, seconds) = entry.groups()
        return ((hours * 60L + minutes) * 60 + seconds) * 1000
    }

    private fun big() = InkTextView(activity).apply { bigText() }

    private fun InkTextView.bigText() {
        fittedScale = BIG_SCALE
        isBold = true
        gravity = Gravity.CENTER_HORIZONTAL
        maxLines = 1
    }

    private fun wide() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    private fun now() = Instant.now().toEpochMilli()

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val ENTRY_DIGITS = 6
        const val BIG_SCALE = 2.5f
        const val MIN_DURATION_SCALE = 0.7f
        const val PADDING_DP = 16f
        const val GAP_DP = 8f
    }
}
