package io.github.andreygladkov.inklauncher.notify

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import io.github.andreygladkov.inklauncher.StartRight

/** What the listener service last saw; the home screen reads it and is told of changes, all on the main thread. */
object NotificationFeed {
    private val observers = LinkedHashSet<() -> Unit>()
    private var listener: InkNotificationListener? = null

    var notifications: List<InkNotification> = emptyList()
        private set

    fun observe(observer: () -> Unit) {
        observers += observer
    }

    fun stopObserving(observer: () -> Unit) {
        observers -= observer
    }

    fun isAccessGranted(context: Context) = context.getSystemService(NotificationManager::class.java)
        .isNotificationListenerAccessGranted(ComponentName(context, InkNotificationListener::class.java))

    fun requestAccess(context: Context) {
        val component = ComponentName(context, InkNotificationListener::class.java).flattenToString()
        try {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    fun open(context: Context, notification: InkNotification) {
        runCatching { notification.contentIntent?.send(context, 0, null, null, null, null, StartRight.lent()) }
        if (notification.isAutoCancel) dismiss(notification)
    }

    fun dismiss(notification: InkNotification) {
        listener?.dismiss(notification.key)
    }

    fun dismissAll() {
        listener?.cancelAllNotifications()
    }

    internal fun connect(service: InkNotificationListener) {
        listener = service
    }

    internal fun disconnect(service: InkNotificationListener) {
        if (listener === service) listener = null
        publish(emptyList())
    }

    fun publish(notifications: List<InkNotification>) {
        if (notifications == this.notifications) return
        this.notifications = notifications
        observers.toList().forEach { it() }
    }
}
