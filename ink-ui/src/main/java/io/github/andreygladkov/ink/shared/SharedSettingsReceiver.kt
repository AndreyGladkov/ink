package io.github.andreygladkov.ink.shared

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Takes settings another ink app has just changed. Exported with no permission for the reason given on [SharedSettingsProvider]. */
class SharedSettingsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SharedSettings.ACTION) return
        if (SharedSettings.adopt(context) { intent.extras }) ResumedActivity.recreate()
    }
}
