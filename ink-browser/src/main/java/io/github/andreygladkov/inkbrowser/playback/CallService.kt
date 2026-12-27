package io.github.andreygladkov.inkbrowser.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.IBinder
import io.github.andreygladkov.inkbrowser.Browser
import io.github.andreygladkov.inkbrowser.MainActivity
import io.github.andreygladkov.inkbrowser.R
import io.github.andreygladkov.ink.R as InkR

/** Lets a site go on with a call while the phone is locked, tells that the camera or the microphone is on, and turns them off. */
class CallService : Service() {
    private val browser by lazy { Browser.of(this) }
    private val follow: () -> Unit = { if (!browser.hasCameraOn && !browser.hasMicrophoneOn) stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val used = (if (browser.hasCameraOn) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0) or (if (browser.hasMicrophoneOn) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
        val isShown = show(if (used == 0) ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST else used)
        if (intent?.action == ACTION_STOP) browser.stopRecording()
        browser.onRecording = follow
        if (isShown) follow() else stopSelf()
        return START_NOT_STICKY
    }

    /** Android refuses it once the app is off the screen or has lost the permission. */
    private fun show(types: Int): Boolean = try {
        startForeground(ON, notification(), types)
        true
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }

    override fun onTaskRemoved(rootIntent: Intent?) = browser.stopRecording()

    override fun onDestroy() {
        browser.onRecording = null
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.tab_recording), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0, Intent(this, CallService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_recording)
            .setContentTitle(getString(R.string.tab_recording))
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, InkR.drawable.ic_close), getString(R.string.recording_stop), stop).build())
            .build()
    }

    companion object {
        private const val CHANNEL = "call"
        private const val ON = 3
        private const val ACTION_STOP = "stop"

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, CallService::class.java))
            } catch (_: IllegalStateException) {
            }
        }
    }
}
