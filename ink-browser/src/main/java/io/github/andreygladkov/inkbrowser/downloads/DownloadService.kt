package io.github.andreygladkov.inkbrowser.downloads

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import io.github.andreygladkov.inkbrowser.Browser
import io.github.andreygladkov.inkbrowser.R
import io.github.andreygladkov.ink.R as InkR

/** Keeps the app running while files are saved, with their progress in the notification. */
class DownloadService : Service() {
    private val downloads by lazy { Browser.of(this).downloads }
    private val show: () -> Unit = {
        if (downloads.running.isEmpty()) stopSelf() else getSystemService(NotificationManager::class.java).notify(PROGRESS, progress())
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(PROGRESS, progress(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (intent?.action == ACTION_CANCEL) downloads.cancelAll()
        downloads.listen(show)
        show()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) = downloads.cancelAll()

    override fun onDestroy() {
        downloads.stopListening(show)
        super.onDestroy()
    }

    private fun progress(): Notification {
        val running = downloads.running
        val single = running.singleOrNull()
        val cancel = PendingIntent.getService(this, 0, Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE)
        return builder(this).setContentTitle(single?.offer?.name ?: getString(R.string.downloads_running, running.size))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, getString(InkR.string.editor_cancel), cancel).build())
            .apply { single?.percent?.let { setContentText("$it %").setProgress(100, it, false) } }
            .build()
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val PROGRESS = 1
        private const val FIRST_SAVED = 100
        private const val ACTION_CANCEL = "cancel"

        /** Android 12 refuses a service to an app no longer on the screen; the file is then saved for as long as the app is left running. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, DownloadService::class.java))
            } catch (_: IllegalStateException) {
            }
        }

        fun tellSaved(context: Context, download: Downloads.Running, open: Intent) {
            val id = FIRST_SAVED + download.id
            context.getSystemService(NotificationManager::class.java).notify(id, builder(context).setContentTitle(download.offer.name)
                .setContentText(context.getString(R.string.download_open))
                .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true)
                .build())
        }

        private fun builder(context: Context): Notification.Builder {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.downloads), NotificationManager.IMPORTANCE_LOW))
            return Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_download)
        }
    }
}
