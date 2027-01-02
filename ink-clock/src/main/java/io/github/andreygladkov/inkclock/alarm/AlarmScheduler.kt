package io.github.andreygladkov.inkclock.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import io.github.andreygladkov.inkclock.ClockPrefs
import io.github.andreygladkov.inkclock.MainActivity
import io.github.andreygladkov.inkclock.SetAlarm
import io.github.andreygladkov.inkclock.pomodoro.PomodoroActions
import io.github.andreygladkov.inkclock.ring.RingService
import io.github.andreygladkov.inkclock.timer.TimerActions
import java.time.ZonedDateTime

data class NextAlarm(val alarm: Alarm, val at: ZonedDateTime)

object AlarmScheduler {
    private const val EXTRA_ALARM_ID = "alarm_id"
    private const val LATE_TOLERANCE_MS = 60_000L
    private val RESCHEDULE_ACTIONS = setOf(Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)

    fun next(alarms: List<Alarm>, now: ZonedDateTime): NextAlarm? =
        alarms.mapNotNull { alarm -> alarm.nextRing(now)?.let { NextAlarm(alarm, it) } }.minByOrNull { it.at }

    /** Only the earliest alarm is handed to the system; each ring reschedules, so the rest follow in turn. */
    fun reschedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val upcoming = next(AlarmStore.of(context).all(), ZonedDateTime.now())
        if (upcoming == null) {
            manager.cancel(fire(context, null))
            ClockPrefs.saveSetAlarm(context, null)
            return
        }
        val show = PendingIntent.getActivity(context, 0, MainActivity.intent(context), PendingIntent.FLAG_IMMUTABLE)
        val info = AlarmManager.AlarmClockInfo(upcoming.at.toInstant().toEpochMilli(), show)
        manager.setAlarmClock(info, fire(context, upcoming.alarm.id))
        ClockPrefs.saveSetAlarm(context, SetAlarm(info.triggerTime, currentBoot(context)))
    }

    /** Sets again what a force stop may have erased, and remembers to tell the user if it did. */
    fun restore(context: Context) {
        if (wasAlarmErased(context, System.currentTimeMillis())) ClockPrefs.setAlarmsErased(context, true)
        rescheduleAll(context)
    }

    private fun rescheduleAll(context: Context) {
        reschedule(context)
        TimerActions.reschedule(context)
        PomodoroActions.reschedule(context)
    }

    /**
     * Each ring sets the next alarm, so one left in the past never rang. The system tells only the earliest alarm of all
     * apps: when another app has an earlier one, whether ours is still set stays unknown, and is taken as set. A reboot
     * erases alarms too, which is no reason to warn.
     */
    private fun wasAlarmErased(context: Context, now: Long): Boolean {
        val set = ClockPrefs.setAlarm(context)?.takeIf { it.boot == currentBoot(context) } ?: return false
        if (set.at <= now) return now - set.at > LATE_TOLERANCE_MS
        val earliest = context.getSystemService(AlarmManager::class.java).nextAlarmClock ?: return true
        return earliest.triggerTime > set.at
    }

    private fun currentBoot(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    private fun fire(context: Context, alarmId: Int?): PendingIntent {
        val intent = Intent(context, FireReceiver::class.java)
        alarmId?.let { intent.putExtra(EXTRA_ALARM_ID, it) }
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    class FireReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val id = intent.getIntExtra(EXTRA_ALARM_ID, -1)
            if (id >= 0) RingService.startAlarm(context, id) else reschedule(context)
        }
    }

    class RescheduleReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action !in RESCHEDULE_ACTIONS) return
            // A clock moved forward leaves the alarm in the past for a moment, though nothing erased it.
            if (intent.action == Intent.ACTION_TIME_CHANGED) rescheduleAll(context) else restore(context)
        }
    }
}
