package io.github.andreygladkov.inkchats.chat

import org.drinkless.tdlib.TdApi
import java.util.TreeMap

/**
 * A stretch of one chat's messages without holes, oldest first, kept up to date from TDLib's updates. New messages join
 * it only while it reaches the newest one.
 */
class ChatHistory(private val chatId: Long) {
    private val messages = TreeMap<Long, TdApi.Message>()

    var hasAll = false
        private set

    var hasNewest = true
        private set

    val all: List<TdApi.Message> get() = messages.values.toList()
    val size: Int get() = messages.size
    val newestId: Long get() = messages.lastEntry()?.key ?: 0
    val oldestId: Long get() = messages.firstEntry()?.key ?: 0

    operator fun contains(id: Long) = id in messages

    operator fun get(id: Long): TdApi.Message? = messages[id]

    /** [from] is the message the older ones were asked for from, 0 for the newest. */
    fun addOlder(loaded: TdApi.Messages, from: Long) {
        val older = loaded.messages.filterNotNull()
        join(older)
        hasAll = older.none { from == 0L || it.id < from }
    }

    fun addNewer(loaded: TdApi.Messages, from: Long, lastInChat: Long) {
        val newer = loaded.messages.filterNotNull()
        join(newer)
        hasNewest = newer.none { it.id > from } || lastInChat != 0L && newestId >= lastInChat
    }

    /** From now on messages may come that TDLib does not tell of. */
    fun detach() {
        hasNewest = messages.isEmpty()
    }

    /** With [endsAtNewest] off the history is about to be loaded from the middle of the chat. */
    fun clear(endsAtNewest: Boolean) {
        messages.clear()
        hasAll = false
        hasNewest = endsAtNewest
    }

    private fun join(loaded: List<TdApi.Message>) = loaded.forEach { messages[it.id] = it }

    /** True when the chat now reads differently. */
    fun apply(update: TdApi.Object): Boolean {
        when (update) {
            is TdApi.UpdateNewMessage -> {
                if (update.message.chatId != chatId || !hasNewest || update.message.schedulingState != null) return false
                messages[update.message.id] = update.message
            }
            is TdApi.UpdateMessageSendSucceeded -> replace(update.message, update.oldMessageId) || return false
            is TdApi.UpdateMessageSendFailed -> replace(update.message, update.oldMessageId) || return false
            is TdApi.UpdateMessageContent -> {
                if (update.chatId != chatId) return false
                val message = messages[update.messageId] ?: return false
                message.content = update.newContent
            }
            is TdApi.UpdateMessageEdited -> {
                if (update.chatId != chatId) return false
                val message = messages[update.messageId] ?: return false
                message.editDate = update.editDate
                message.replyMarkup = update.replyMarkup
            }
            is TdApi.UpdateDeleteMessages -> {
                // Messages that only leave TDLib's memory are reported the same way, with isPermanent off.
                if (update.chatId != chatId || !update.isPermanent) return false
                val isChanged = update.messageIds.map(messages::remove).any { it != null }
                if (messages.isEmpty()) hasNewest = true
                return isChanged
            }
            is TdApi.UpdateChatReadOutbox -> return update.chatId == chatId
            else -> return false
        }
        return true
    }

    private fun replace(message: TdApi.Message, oldId: Long): Boolean {
        if (message.chatId != chatId || message.schedulingState != null) return false
        val wasHere = messages.remove(oldId) != null
        if (hasNewest) messages[message.id] = message
        return wasHere || hasNewest
    }
}
