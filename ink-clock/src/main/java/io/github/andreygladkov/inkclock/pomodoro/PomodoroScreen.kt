package io.github.andreygladkov.inkclock.pomodoro

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.eink.MonochromeIcons
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkclock.R
import io.github.andreygladkov.inkclock.TabScreen
import io.github.andreygladkov.inkclock.alarm.AlarmLabels
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

class PomodoroScreen(private val activity: Activity) : LinearLayout(activity), TabScreen {
    private val store = PomodoroStore.of(activity)
    private val style = InkStyle.of(activity)
    private val padding = dp(PADDING_DP)
    private val title = InkTextView(activity).apply {
        textScale = InkStyle.DISPLAY_SCALE
        isBold = true
        gravity = Gravity.CENTER_HORIZONTAL
    }
    private val status = InkTextView(activity).apply { gravity = Gravity.CENTER_HORIZONTAL }
    private val tomato = TomatoView(activity)

    /** Starts or stops the phase from the page row, where the stopwatch keeps its start. */
    val primaryAction = iconButton(activity, R.drawable.ic_play, "")
    private val skipAction = iconButton(activity, R.drawable.ic_skip_next, activity.getString(R.string.pomodoro_skip_break)).apply {
        setOnClickListener { PomodoroActions.skipBreak(activity); show() }
    }
    private var deskClockAction: View? = null
    private val today = InkTextView(activity).apply {
        textScale = InkStyle.SECONDARY_SCALE
        gravity = Gravity.CENTER_HORIZONTAL
    }
    private val tomatoes = LinearLayout(activity).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_HORIZONTAL
    }
    private var shownTomatoes: Pair<Int, Int>? = null
    private val tick = Runnable { show() }

    init {
        orientation = VERTICAL
        setPadding(padding, padding, padding, padding)
        addView(title, wide())
        addView(status, wide())
        addView(tomato, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = padding; bottomMargin = padding })
        addView(today, wide())
        addView(tomatoes, wide().apply { topMargin = padding / 2 })
    }

    override fun endActions(deskClock: View): List<View> {
        deskClockAction = deskClock
        return listOf(deskClock, skipAction)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        shownTomatoes?.let { (done, goal) -> post { showTomatoes(done, goal) } }
    }

    override fun onResume() = show()

    override fun onPause() {
        removeCallbacks(tick)
        keepScreenOn(false)
    }

    private fun show() {
        removeCallbacks(tick)
        val now = Instant.now().toEpochMilli()
        if (PomodoroActions.finishIfDue(activity, now)) return show()
        val pomodoro = store.pomodoro()
        val plan = store.plan()
        title.text = PomodoroLabels.phase(activity, pomodoro.phase)
        tomato.dial = PomodoroDial.of(pomodoro, plan, now)
        val isBreak = pomodoro.phase != Phase.WORK
        skipAction.visibility = if (isBreak) VISIBLE else GONE
        deskClockAction?.visibility = if (isBreak) GONE else VISIBLE
        val endsAt = pomodoro.endsAt(plan)
        if (endsAt == null) {
            status.text = activity.getString(R.string.duration_minutes, plan.minutes(pomodoro.phase).toLong())
            bindAction(R.drawable.ic_play, PomodoroLabels.startButton(activity, pomodoro.phase)) { PomodoroActions.start(activity) }
        } else {
            val left = (endsAt - now + MINUTE_MS - 1) / MINUTE_MS
            status.text = activity.getString(R.string.pomodoro_left, left,
                AlarmLabels(activity).time(Instant.ofEpochMilli(endsAt).atZone(ZoneId.systemDefault())))
            bindAction(R.drawable.ic_stop_square, activity.getString(R.string.stop)) { PomodoroActions.stop(activity) }
            postDelayed(tick, MINUTE_MS - (now - pomodoro.startedAt!!) % MINUTE_MS)
        }
        showToday(pomodoro, plan, PomodoroActions.today(now))
        keepScreenOn(pomodoro.isRunning && store.keepsScreenOn)
    }

    private fun bindAction(icon: Int, description: String, action: () -> Unit) {
        primaryAction.icon = icon
        primaryAction.contentDescription = description
        primaryAction.setOnClickListener {
            action()
            show()
        }
    }

    private fun showToday(pomodoro: Pomodoro, plan: PomodoroPlan, day: Long) {
        val done = pomodoro.doneOn(day)
        val untilLongBreak = plan.cycleLength - pomodoro.cycleDone
        today.text = listOfNotNull(
            activity.getString(R.string.pomodoro_today, done, plan.dailyGoal),
            untilLongBreak.takeIf { it > 0 }?.let { activity.getString(R.string.pomodoro_until_long_break, it) },
        ).joinToString(" · ")
        showTomatoes(done, plan.dailyGoal)
    }

    private fun showTomatoes(done: Int, goal: Int) {
        shownTomatoes = done to goal
        tomatoes.removeAllViews()
        val count = maxOf(goal, done).coerceAtMost(MAX_TOMATOES)
        if (count == 0) return
        val gap = dp(TOMATO_GAP_DP)
        val room = width - paddingLeft - paddingRight
        val size = if (room > 0) minOf(dp(TOMATO_DP), (room - gap * (count - 1)) / count).coerceAtLeast(1) else dp(TOMATO_DP)
        for (index in 0 until count) {
            val icon = if (index < done) R.drawable.ic_tomato_done else R.drawable.ic_tab_pomodoro
            tomatoes.addView(ImageView(activity).apply { setImageBitmap(MonochromeIcons.bitmap(activity, icon, size, style.foreground)) },
                LayoutParams(size, size).apply { if (index > 0) marginStart = gap })
        }
    }

    private fun keepScreenOn(on: Boolean) {
        if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun wide() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val PADDING_DP = 16f
        const val TOMATO_DP = 24f
        const val TOMATO_GAP_DP = 4f
        const val MAX_TOMATOES = 11
        const val MINUTE_MS = 60_000L
    }
}
