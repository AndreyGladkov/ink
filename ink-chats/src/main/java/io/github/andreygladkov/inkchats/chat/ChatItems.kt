package io.github.andreygladkov.inkchats.chat

import io.github.andreygladkov.inkchats.MessageBody
import io.github.andreygladkov.inkchats.media.Media
import java.time.LocalDate

/** [messageId] is 0 when the message replied to is not in this chat. */
data class Reply(val messageId: Long, val text: String)

data class Failure(val canRetry: Boolean, val reason: String)

enum class Delivery { INCOMING, SENDING, FAILED, SENT, READ }

data class ChatMessage(val id: Long, val date: Long, val senderId: Long, val sender: String, val body: MessageBody, val delivery: Delivery,
    val media: Media? = null, val canSave: Boolean = false, val failure: Failure? = null, val reply: Reply? = null,
    val buttons: List<List<MessageButton>> = emptyList()) {
    val words get() = body.text
    val isOutgoing get() = delivery != Delivery.INCOMING
}

/** A question about an advertisement asked in its place, or with no [options] a text to read. */
class AdQuestion(val text: String, val options: List<Option>) {
    class Option(val text: String, val id: ByteArray)
}

data class Ad(val id: Long, val title: String, val body: MessageBody, val picture: Media.Photo?, val button: String, val url: String,
    val isRecommended: Boolean, val canReport: Boolean, val about: String, val question: AdQuestion? = null)

sealed interface ChatItem {
    val id: Long

    data class Day(val day: LocalDate) : ChatItem {
        override val id: Long get() = -1 - day.toEpochDay()
    }

    data class Bubble(val message: ChatMessage, val showSender: Boolean, val showTime: Boolean) : ChatItem {
        override val id: Long get() = message.id
    }

    data class Sponsored(val ad: Ad) : ChatItem {
        override val id: Long get() = ad.id
    }
}

object ChatItems {
    private const val RUN_GAP_MS = 5 * 60_000L

    fun build(messages: List<ChatMessage>, isGroup: Boolean, dayOf: (Long) -> LocalDate): List<ChatItem> = buildList {
        messages.forEachIndexed { index, message ->
            val day = dayOf(message.date)
            val previous = messages.getOrNull(index - 1)
            val next = messages.getOrNull(index + 1)
            if (previous == null || dayOf(previous.date) != day) add(ChatItem.Day(day))
            val startsRun = previous == null || !isRun(previous, message, dayOf)
            val endsRun = next == null || !isRun(message, next, dayOf) || message.delivery != next.delivery
            add(ChatItem.Bubble(message, isGroup && !message.isOutgoing && startsRun, endsRun || message.delivery == Delivery.FAILED))
        }
    }

    private fun isRun(one: ChatMessage, next: ChatMessage, dayOf: (Long) -> LocalDate) =
        one.isOutgoing == next.isOutgoing && one.senderId == next.senderId && next.date - one.date < RUN_GAP_MS && dayOf(one.date) == dayOf(next.date)
}
