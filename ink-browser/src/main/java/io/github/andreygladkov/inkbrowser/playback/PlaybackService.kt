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
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import io.github.andreygladkov.inkbrowser.Browser
import io.github.andreygladkov.inkbrowser.MainActivity
import io.github.andreygladkov.inkbrowser.R
import io.github.andreygladkov.ink.R as InkR

/**
 * Keeps a page sounding while the phone is locked or another app is open, with its controls on the lock screen.
 * It leaves by itself once the browser is back: Android crashes an app whose service is stopped from outside before it showed its notification.
 */
class PlaybackService : Service() {
    private val browser by lazy { Browser.of(this) }
    private val playback get() = browser.playback
    private val main = Handler(Looper.getMainLooper())
    private val leave = Runnable(::stopSelf)
    private lateinit var session: MediaSession

    private val show: () -> Unit = {
        if (playback.source == null || browser.screen != null) stopSelf() else {
            main.removeCallbacks(leave)
            if (!playback.isPlaying && !playback.isInterrupted) main.postDelayed(leave, PAUSED_FOR_MS)
            describe()
            getSystemService(NotificationManager::class.java).notify(PLAYING, notification())
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "InkBrowser").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = playback.play()

                override fun onPause() = playback.pause()

                override fun onStop() = close()
            })
            isActive = true
        }
        describe()
        startForeground(PLAYING, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        playback.listen(show)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (playback.source == null) stopSelf()
        when (intent?.action) {
            ACTION_PLAY -> playback.play()
            ACTION_PAUSE -> playback.pause()
            ACTION_CLOSE -> close()
            else -> show()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) = close()

    override fun onDestroy() {
        main.removeCallbacks(leave)
        playback.stopListening(show)
        session.release()
        super.onDestroy()
    }

    private fun close() {
        playback.pause()
        stopSelf()
    }

    private fun describe() {
        val source = playback.source
        session.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, source?.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, source?.site)
            .build())
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP)
            .setState(if (playback.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
            .build())
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.playback), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val turn = if (playback.isPlaying) action(R.drawable.ic_pause, R.string.playback_pause, ACTION_PAUSE) else action(R.drawable.ic_play, R.string.playback_play, ACTION_PLAY)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(playback.source?.title)
            .setContentText(playback.source?.site)
            .setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(playback.isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(turn)
            .addAction(action(InkR.drawable.ic_close, R.string.playback_close, ACTION_CLOSE))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1))
            .build()
    }

    private fun action(icon: Int, label: Int, action: String) = Notification.Action.Builder(Icon.createWithResource(this, icon), getString(label),
        PendingIntent.getService(this, 0, Intent(this, PlaybackService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)).build()

    companion object {
        private const val CHANNEL = "playback"
        private const val PLAYING = 2
        private const val PAUSED_FOR_MS = 10 * 60 * 1000L
        private const val ACTION_PLAY = "play"
        private const val ACTION_PAUSE = "pause"
        private const val ACTION_CLOSE = "close"

        /** Only a moment after the app leaves the screen, as later Android refuses it a service. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, PlaybackService::class.java))
            } catch (_: IllegalStateException) {
            }
        }
    }
}
