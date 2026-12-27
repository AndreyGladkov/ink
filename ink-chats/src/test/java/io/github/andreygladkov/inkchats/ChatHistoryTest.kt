package io.github.andreygladkov.inkchats

import io.github.andreygladkov.inkchats.chat.ChatHistory
import io.github.andreygladkov.inkchats.chat.ChatItem
import io.github.andreygladkov.inkchats.chat.ChatItems
import io.github.andreygladkov.inkchats.chat.ChatMessage
import io.github.andreygladkov.inkchats.chat.Delivery
import org.drinkless.tdlib.TdApi
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatHistoryTest {
    private val history = ChatHistory(Samples.ANNA)

    private fun text(id: Long) = Samples.text(id, Samples.ANNA, "$id")

    private val ids get() = history.all.map { it.id }

    @Test
    fun `older messages go before the loaded ones until none are left`() {
        history.addOlder(Samples.messages(text(5), text(6)), 0)
        history.addOlder(Samples.messages(text(3), text(4)), 5)
        assertEquals(listOf(3L, 4L, 5L, 6L), ids)
        assertFalse(history.hasAll)
        history.addOlder(Samples.messages(), 3)
        assertTrue(history.hasAll)
    }

    @Test
    fun `a first answer with only a message already here is not the end`() {
        history.apply(TdApi.UpdateNewMessage(text(6)))
        history.addOlder(Samples.messages(text(6)), 0)
        assertFalse(history.hasAll)
        history.addOlder(Samples.messages(text(6)), 6)
        assertTrue(history.hasAll)
    }

    @Test
    fun `after a break new messages wait until the ones before them are loaded`() {
        history.addOlder(Samples.messages(text(1), text(2)), 0)
        history.detach()
        assertFalse(history.apply(TdApi.UpdateNewMessage(text(90))))
        history.addNewer(Samples.messages(text(2), text(3), text(4)), 2, 90)
        assertFalse(history.hasNewest)
        history.addNewer(Samples.messages(text(4), text(90)), 4, 90)
        assertTrue(history.hasNewest)
        assertEquals(listOf(1L, 2L, 3L, 4L, 90L), ids)
    }

    @Test
    fun `a message sent just before a break leaves no hole when it gets its id`() {
        history.addOlder(Samples.messages(text(1), text(2)), 0)
        history.apply(TdApi.UpdateNewMessage(text(3)))
        history.detach()
        assertTrue(history.apply(TdApi.UpdateMessageSendSucceeded(text(80), 3)))
        assertEquals(listOf(1L, 2L), ids)
    }

    @Test
    fun `a sent message takes the id the server gave it`() {
        history.apply(TdApi.UpdateNewMessage(text(100)))
        assertTrue(history.apply(TdApi.UpdateMessageSendSucceeded(text(7), 100)))
        assertEquals(listOf(7L), ids)
    }

    @Test
    fun `messages dropped only from memory stay on the screen`() {
        history.addOlder(Samples.messages(text(1), text(2)), 0)
        assertFalse(history.apply(TdApi.UpdateDeleteMessages(Samples.ANNA, longArrayOf(1), false, true)))
        assertTrue(history.apply(TdApi.UpdateDeleteMessages(Samples.ANNA, longArrayOf(2), true, false)))
        assertEquals(listOf(1L), ids)
    }

    @Test
    fun `other chats change nothing`() {
        assertFalse(history.apply(TdApi.UpdateNewMessage(Samples.text(1, Samples.GROUP, "мимо"))))
        assertEquals(0, history.size)
    }

    @Test
    fun `a run of messages names its sender first and its time last`() {
        fun at(id: Long, minute: Int, sender: Long, delivery: Delivery = Delivery.INCOMING) =
            ChatMessage(id, minute * 60_000L, sender, "$sender", MessageBody("$id"), delivery)

        val items = ChatItems.build(listOf(at(1, 0, 7), at(2, 1, 7), at(3, 2, 8), at(4, 3, 9, Delivery.READ), at(5, 4, 9, Delivery.SENT)), isGroup = true) {
            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
        }
        assertTrue(items.first() is ChatItem.Day)
        val bubbles = items.filterIsInstance<ChatItem.Bubble>()
        assertEquals(listOf(true, false, true, false, false), bubbles.map { it.showSender })
        assertEquals(listOf(false, true, true, true, true), bubbles.map { it.showTime })
    }

    @Test
    fun `a message scheduled for later is not among the sent ones`() {
        fun scheduled(id: Long) = text(id).apply { schedulingState = TdApi.MessageSchedulingStateSendAtDate(2_000_000_000, 0) }
        history.addOlder(Samples.messages(text(1), text(2)), 0)
        assertFalse(history.apply(TdApi.UpdateNewMessage(scheduled(900))))
        assertFalse(history.apply(TdApi.UpdateMessageSendSucceeded(scheduled(901), 900)))
        assertTrue(history.apply(TdApi.UpdateNewMessage(text(3))))
        assertEquals(listOf(1L, 2L, 3L), ids)
    }
}
