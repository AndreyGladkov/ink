package io.github.andreygladkov.inkclock

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** The alarm last handed to the system, and the boot it was handed over in. */
data class SetAlarm(val at: Long, val boot: Int)

object ClockPrefs {
    val SNOOZE_CHOICES = listOf(5, 10, 15, 20)
    val RING_CHOICES = listOf(5, 10, 20, 30)
    private const val PREFS = "clock"
    private const val PREF_SNOOZE_MINUTES = "snooze_minutes"
    private const val PREF_RING_MINUTES = "ring_minutes"
    private const val PREF_SET_ALARM_AT = "set_alarm_at"
    private const val PREF_SET_ALARM_BOOT = "set_alarm_boot"
    private const val PREF_ALARMS_ERASED = "alarms_erased"
    private const val DEFAULT_SNOOZE_MINUTES = 10
    private const val DEFAULT_RING_MINUTES = 10

    /** Alarms ring after a reboot before the first unlock, so everything a ring reads lives in device-protected storage. */
    fun deviceStorage(context: Context): Context = context.createDeviceProtectedStorageContext()

    fun snoozeMinutes(context: Context) = prefs(context).getInt(PREF_SNOOZE_MINUTES, DEFAULT_SNOOZE_MINUTES)

    fun setSnoozeMinutes(context: Context, minutes: Int) = prefs(context).edit { putInt(PREF_SNOOZE_MINUTES, minutes) }

    fun ringMinutes(context: Context) = prefs(context).getInt(PREF_RING_MINUTES, DEFAULT_RING_MINUTES)

    fun setRingMinutes(context: Context, minutes: Int) = prefs(context).edit { putInt(PREF_RING_MINUTES, minutes) }

    fun setAlarm(context: Context): SetAlarm? = prefs(context).run {
        if (contains(PREF_SET_ALARM_AT)) SetAlarm(getLong(PREF_SET_ALARM_AT, 0), getInt(PREF_SET_ALARM_BOOT, 0)) else null
    }

    fun saveSetAlarm(context: Context, alarm: SetAlarm?) = prefs(context).edit {
        if (alarm == null) remove(PREF_SET_ALARM_AT) else putLong(PREF_SET_ALARM_AT, alarm.at).putInt(PREF_SET_ALARM_BOOT, alarm.boot)
    }

    fun wereAlarmsErased(context: Context) = prefs(context).getBoolean(PREF_ALARMS_ERASED, false)

    fun setAlarmsErased(context: Context, wereErased: Boolean) = prefs(context).edit { putBoolean(PREF_ALARMS_ERASED, wereErased) }

    private fun prefs(context: Context): SharedPreferences = deviceStorage(context).getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
