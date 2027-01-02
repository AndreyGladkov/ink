package io.github.andreygladkov.inkclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.andreygladkov.ink.shared.StoppedApps

/** Exported with no permission: the ink apps are signed with different keys, and a stray call only sets the same alarms again. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == StoppedApps.ACTION_WAKE) AlarmScheduler.restore(context)
    }
}
