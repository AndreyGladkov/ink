package io.github.andreygladkov.inklauncher.notify

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLooper
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class NotificationFeedTest {
    private var calls = 0
    private val observer: () -> Unit = { calls++ }

    @After fun clear() {
        NotificationFeed.stopObserving(observer)
        NotificationFeed.publish(emptyList())
    }

    @Test fun observersHearOnlyOfAChangedList() {
        NotificationFeed.observe(observer)
        val mail = InkNotification("1", "com.mail", "Письмо", "", postedAt = 1)
        NotificationFeed.publish(listOf(mail))
        NotificationFeed.publish(listOf(mail))
        NotificationFeed.publish(listOf(mail.copy(text = "Новое")))
        assertEquals(2, calls)
    }

    @Test fun dismissingTheLastOfAGroupTakesItsSummaryAlong() {
        post(SUMMARY, FIRST, SECOND)
        dismiss(FIRST)
        reportRemoved(FIRST)
        assertEquals(listOf(SUMMARY, SECOND), active())
        dismiss(SECOND)
        reportRemoved(SECOND)
        assertEquals(emptyList(), active())
    }

    @Test fun theSummaryGoesWhenTheLastTwoAreDismissedBeforeTheListIsRedrawn() {
        post(SUMMARY, FIRST, SECOND)
        dismiss(FIRST)
        dismiss(SECOND)
        reportRemoved(FIRST)
        reportRemoved(SECOND)
        assertEquals(emptyList(), active())
    }

    @Test fun aMessageThatCameUnseenKeepsTheSummary() {
        post(SUMMARY, FIRST)
        shadowOf(listener).addActiveNotification(PACKAGE, SECOND, posted(SECOND))
        dismiss(FIRST)
        reportRemoved(FIRST)
        assertEquals(listOf(SUMMARY, SECOND), active())
    }

    @Test fun aRemovalByTheAppItselfLeavesItsSummary() {
        post(SUMMARY, FIRST)
        val removed = sbn(FIRST)
        listener.cancelNotification(removed.key)
        listener.onNotificationRemoved(removed, ranking)
        assertEquals(listOf(SUMMARY), active())
    }

    @Test fun aSummaryOnItsWayOutIsNotShownUntilItIsPostedAgain() {
        post(SUMMARY, FIRST)
        dismiss(FIRST)
        reportRemoved(FIRST)
        shadowOf(listener).addActiveNotification(PACKAGE, SUMMARY, posted(SUMMARY))
        listener.onNotificationRankingUpdate(ranking)
        ShadowLooper.idleMainLooper()
        assertEquals(emptyList(), NotificationFeed.notifications)
        listener.onNotificationPosted(sbn(SUMMARY), ranking)
        ShadowLooper.idleMainLooper()
        assertEquals(1, NotificationFeed.notifications.size)
    }

    private val listener by lazy { Robolectric.buildService(InkNotificationListener::class.java).create().get() }
    private val ranking = Shadow.newInstanceOf(NotificationListenerService.RankingMap::class.java)
    private val removed = mutableMapOf<Int, StatusBarNotification>()

    private fun post(vararg ids: Int) {
        ids.forEach { shadowOf(listener).addActiveNotification(PACKAGE, it, posted(it)) }
        listener.onListenerConnected()
        ShadowLooper.idleMainLooper()
    }

    private fun dismiss(id: Int) {
        val sbn = sbn(id)
        removed[id] = sbn
        NotificationFeed.dismiss(NotificationFeed.notifications.single { it.key == sbn.key })
    }

    private fun reportRemoved(id: Int) {
        listener.onNotificationRemoved(removed.getValue(id), ranking)
        ShadowLooper.idleMainLooper()
    }

    private fun sbn(id: Int) = listener.activeNotifications.single { it.id == id }

    private fun active() = listener.activeNotifications.map { it.id }.sorted()

    private fun posted(id: Int): Notification =
        Notification.Builder(ApplicationProvider.getApplicationContext<Context>(), "messages").setGroup("g").setGroupSummary(id == SUMMARY).build()

    private companion object {
        const val PACKAGE = "chat"
        const val SUMMARY = 0
        const val FIRST = 1
        const val SECOND = 2
    }
}
