package io.github.andreygladkov.ink.shared

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** For an app the system calls by itself, such as for a reminder or a call: being woken is enough to be called again. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}
