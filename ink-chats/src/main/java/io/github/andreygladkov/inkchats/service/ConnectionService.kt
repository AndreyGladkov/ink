package io.github.andreygladkov.inkchats.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.chats.MainActivity
import io.github.andreygladkov.inkchats.session
import io.github.andreygladkov.inkchats.td.Session
import org.drinkless.tdlib.TdApi

/** Keeps the process, and TDLib's connection with it, alive: there is no push service to wake the app for a message. */
class ConnectionService : Service() {
    private val observer: (TdApi.Object) -> Unit = { update ->
        if (update is TdApi.UpdateAuthorizationState && update.authorizationState is TdApi.AuthorizationStateLoggingOut) stopSelf()
    }

    override fun onCreate() {
        super.onCreate()
        session.observe(observer)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.service_running))
            .setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, openedAsLeft(), PendingIntent.FLAG_IMMUTABLE))
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        } catch (_: IllegalStateException) {
            // Android 12+ throws ForegroundServiceStartNotAllowedException, a subclass absent from Android 11, when it
            // recreates this service itself while the app may not start one from the background.
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun openedAsLeft() = Intent(this, MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    override fun onDestroy() {
        super.onDestroy()
        session.stopObserving(observer)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val PREF_BACKGROUND = "background_connection"
        private const val CHANNEL = "connection"
        private const val NOTIFICATION_ID = 1

        fun isWanted(context: Context) = context.inkPrefs().getBoolean(PREF_BACKGROUND, true) && context.inkPrefs().getBoolean(Session.PREF_LOGGED_IN, false)

        fun startIfWanted(context: Context) {
            if (isWanted(context)) ContextCompat.startForegroundService(context, Intent(context, ConnectionService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ConnectionService::class.java))
        }

        /**
         * Android shows a notification for as long as the service runs, and only the user can turn it off, in the
         * settings of its channel; the service runs on without it.
         */
        fun isNotificationShown(context: Context) =
            context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

        fun notificationSettings(context: Context): Intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL)

        fun createChannel(context: Context) = context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.channel_connection), NotificationManager.IMPORTANCE_MIN))
    }
}
