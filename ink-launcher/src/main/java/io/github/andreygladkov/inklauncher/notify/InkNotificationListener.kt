package io.github.andreygladkov.inklauncher.notify

import android.app.Notification
import android.app.NotificationManager
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class InkNotificationListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private val dismissed = mutableSetOf<String>()
    private val leavingSummaries = mutableSetOf<String>()

    override fun onListenerConnected() {
        NotificationFeed.connect(this)
        republish()
    }

    override fun onListenerDisconnected() {
        main.post { NotificationFeed.disconnect(this) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        leavingSummaries -= sbn.key
        republish()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap) {
        leavingSummaries -= sbn.key
        if (dismissed.remove(sbn.key)) cancelSummaryLeftBy(sbn)
        republish()
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap) = republish()

    fun dismiss(key: String) {
        dismissed += key
        cancelNotification(key)
    }

    /**
     * Decided only after the removal, from what is posted by then: cancelling a summary makes the system cancel all of
     * its children, including one that came since the list was drawn.
     */
    private fun cancelSummaryLeftBy(removed: StatusBarNotification) {
        val summary = NotificationGroups.summaryLeftBy(removed.toInk(null), active()) ?: return
        leavingSummaries += summary.key
        cancelNotification(summary.key)
    }

    private fun republish() {
        val notifications = active().filter { it.key !in leavingSummaries }
        main.post { NotificationFeed.publish(notifications) }
    }

    private fun active(): List<InkNotification> {
        val active = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val ranking = runCatching { currentRanking }.getOrNull()
        return active.map { it.toInk(ranking) }
    }

    private fun StatusBarNotification.toInk(rankingMap: RankingMap?): InkNotification {
        val extras = notification.extras
        val ranking = Ranking()
        val silent = rankingMap?.getRanking(key, ranking) == true && (ranking.isAmbient || ranking.importance < NotificationManager.IMPORTANCE_DEFAULT)
        return InkNotification(
            key = key,
            packageName = packageName,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(),
            postedAt = postTime,
            isSilent = silent,
            isClearable = isClearable,
            isAutoCancel = notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
            isOngoing = isOngoing,
            // Since Android 14 a running service's notification is no longer made ongoing unless the app asks.
            isForegroundService = notification.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
            isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            group = if (isGroup) groupKey else null,
            contentIntent = notification.contentIntent,
        )
    }
}
