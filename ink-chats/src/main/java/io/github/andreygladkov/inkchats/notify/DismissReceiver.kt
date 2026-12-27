package io.github.andreygladkov.inkchats.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi

/** Tells TDLib of a swipe; otherwise the next message would bring the dismissed ones back with it. */
class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val group = intent.getIntExtra(EXTRA_GROUP, 0)
        if (group == 0) return
        val session = context.session
        val removal = TdApi.RemoveNotificationGroup(group, intent.getIntExtra(EXTRA_LAST, 0))
        if (session.isReady) return session.send(removal)
        val pending = goAsync()
        var isFinished = false
        val finish = {
            if (!isFinished) pending?.finish()
            isFinished = true
        }
        Handler(Looper.getMainLooper()).postDelayed(finish, MAX_WAIT_MS)
        session.whenReady { session.send(removal) { finish() } }
    }

    companion object {
        private const val EXTRA_GROUP = "group"
        private const val EXTRA_LAST = "last"

        // Android stops an app whose receiver takes 10 seconds.
        private const val MAX_WAIT_MS = 8000L

        fun intent(context: Context, groupId: Int, lastNotificationId: Int): PendingIntent = PendingIntent.getBroadcast(context, groupId,
            Intent(context, DismissReceiver::class.java).putExtra(EXTRA_GROUP, groupId).putExtra(EXTRA_LAST, lastNotificationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
