package io.github.andreygladkov.inkchats.notify

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import io.github.andreygladkov.inkchats.MessageLabels
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.td.Session
import org.drinkless.tdlib.TdApi

/** Shows what TDLib decides to notify of: it already leaves out muted chats and messages read on another device. */
class ChatNotifications(private val context: Context, private val session: Session) {
    private class Group(val chatId: Long, val notifications: List<TdApi.Notification>)

    private val labels = MessageLabels(context)
    private val manager = NotificationManagerCompat.from(context)
    private val groups = HashMap<Int, Group>()

    fun apply(update: TdApi.Object) {
        when (update) {
            is TdApi.UpdateActiveNotifications -> update.groups.filterNot { isCall(it.type) }.forEach { group ->
                put(group.id, group.chatId, group.notifications.toList(), isSilent = true)
            }
            is TdApi.UpdateNotificationGroup -> if (!isCall(update.type)) {
                val kept = groups[update.notificationGroupId]?.notifications.orEmpty().filterNot { it.id in update.removedNotificationIds }
                val isSilent = update.addedNotifications.isEmpty() || update.notificationSoundId == 0L
                put(update.notificationGroupId, update.chatId, (kept + update.addedNotifications).distinctBy { it.id }.sortedBy { it.id }, isSilent)
            }
            is TdApi.UpdateNotification -> groups[update.notificationGroupId]?.let { group ->
                val changed = update.notification
                put(update.notificationGroupId, group.chatId, group.notifications.map { if (it.id == changed.id) changed else it }, isSilent = true)
            }
            is TdApi.UpdateAuthorizationState -> if (update.authorizationState is TdApi.AuthorizationStateLoggingOut) {
                groups.keys.toList().forEach { put(it, 0, emptyList(), isSilent = true) }
            }
        }
    }

    private fun isCall(type: TdApi.NotificationGroupType) = type is TdApi.NotificationGroupTypeCalls

    private fun put(id: Int, chatId: Long, notifications: List<TdApi.Notification>, isSilent: Boolean) {
        if (notifications.isEmpty()) {
            groups.remove(id)
            return manager.cancel(TAG, id)
        }
        val group = Group(chatId, notifications)
        groups[id] = group
        show(id, group, isSilent)
    }

    @SuppressLint("MissingPermission")
    private fun show(id: Int, group: Group, isSilent: Boolean) {
        if (!manager.areNotificationsEnabled()) return
        val chat = session.chats.chat(group.chatId) ?: return
        val isGroup = session.chats.isGroup(chat)
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName(context.getString(R.string.me)).build())
            .setConversationTitle(chat.title.takeIf { isGroup })
            .setGroupConversation(isGroup)
        group.notifications.forEach { notification ->
            val type = notification.type as? TdApi.NotificationTypeNewMessage ?: return@forEach
            val message = type.message
            val sender = session.chats.senderName(message.senderId).ifEmpty { chat.title }
            val text = if (type.showPreview) labels.body(message.content).text else context.getString(R.string.notification_no_preview)
            style.addMessage(text, message.date * 1000L, Person.Builder().setName(sender).build())
        }
        if (style.messages.isEmpty()) return
        manager.notify(TAG, id, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setWhen(group.notifications.last().date * 1000L)
            .setSilent(isSilent)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivities(context, id, ChatActivity.stack(context, group.chatId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setDeleteIntent(DismissReceiver.intent(context, id, group.notifications.last().id))
            .build())
    }

    companion object {
        const val TAG = "chat"
        private const val CHANNEL = "messages"

        fun createChannel(context: Context) = context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.channel_messages), NotificationManager.IMPORTANCE_HIGH))
    }
}
