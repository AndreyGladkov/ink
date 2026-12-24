package io.github.andreygladkov.inkphone.calllog

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import io.github.andreygladkov.inkphone.call.CallLauncher

object MissedCalls {
    /**
     * Telecom counts missed calls until it is told they were seen, and announces those still new in the log after a
     * restart. It does not always update the log itself, so both are done here. Blocks on the call log.
     */
    // TelecomManager lets the default dialer cancel the notification without MODIFY_PHONE_STATE.
    @SuppressLint("MissingPermission")
    fun markSeen(context: Context) {
        if (context.checkSelfPermission(Manifest.permission.WRITE_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
            runCatching { CallLogRepository(context.contentResolver).markMissedRead() }
        }
        if (CallLauncher.isDefaultDialer(context)) {
            runCatching { context.getSystemService(TelecomManager::class.java).cancelMissedCallsNotification() }
        }
    }
}
