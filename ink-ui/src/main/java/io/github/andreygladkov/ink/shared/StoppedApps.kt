package io.github.andreygladkov.ink.shared

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo

/**
 * Wakes the ink apps a force stop has silenced. Some phones force stop an app when its card is closed in the recent
 * apps, which erases its alarms, and the app itself cannot run again until it is opened or another app calls it.
 */
object StoppedApps {
    const val ACTION_WAKE = "io.github.andreygladkov.ink.WAKE"

    @Suppress("DEPRECATION")
    fun wake(context: Context) = context.packageManager.queryBroadcastReceivers(Intent(ACTION_WAKE), 0)
        .map { it.activityInfo.applicationInfo }
        .filter { it.packageName.startsWith(SharedSettings.INK_PACKAGES) && it.flags and ApplicationInfo.FLAG_STOPPED != 0 }
        .forEach { context.sendBroadcast(Intent(ACTION_WAKE).setPackage(it.packageName).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)) }
}
