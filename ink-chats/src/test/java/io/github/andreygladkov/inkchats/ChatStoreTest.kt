package io.github.andreygladkov.inkchats

import io.github.andreygladkov.inkchats.td.ChatStore
import org.drinkless.tdlib.TdApi
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatStoreTest {
    private val store = ChatStore()

    private fun add(chat: TdApi.Chat) = chat.also { store.apply(TdApi.UpdateNewChat(it)) }

    @Test
    fun `the list follows the order TDLib gives and leaves out archived chats`() {
        add(Samples.chat(1, "Один", TdApi.ChatTypePrivate(1), 10))
        add(Samples.chat(2, "Два", TdApi.ChatTypePrivate(2), 20))
        add(Samples.chat(3, "Три", TdApi.ChatTypePrivate(3), 0))
        assertEquals(listOf(2L, 1L), store.mainList().map { it.id })

        store.apply(TdApi.UpdateChatPosition(1, TdApi.ChatPosition(TdApi.ChatListMain(), 30, false, null)))
        store.apply(TdApi.UpdateChatPosition(2, TdApi.ChatPosition(TdApi.ChatListArchive(), 99, false, null)))
        assertEquals(listOf(1L, 2L), store.mainList().map { it.id })

        store.apply(TdApi.UpdateChatPosition(2, TdApi.ChatPosition(TdApi.ChatListMain(), 0, false, null)))
        assertEquals(listOf(1L), store.mainList().map { it.id })
    }

    @Test
    fun `a chat without a setting of its own is muted with its kind`() {
        val channel = add(Samples.chat(Samples.CHANNEL, "Новости", TdApi.ChatTypeSupergroup(200, true), 1))
        val group = add(Samples.chat(Samples.GROUP, "Дача", TdApi.ChatTypeSupergroup(100, false), 2))
        assertFalse(store.isMuted(channel))
        store.apply(TdApi.UpdateScopeNotificationSettings(TdApi.NotificationSettingsScopeChannelChats(), TdApi.ScopeNotificationSettings().apply { muteFor = 1000 }))
        assertTrue(store.isMuted(channel))
        assertFalse(store.isMuted(group))
        store.apply(TdApi.UpdateChatNotificationSettings(Samples.CHANNEL, TdApi.ChatNotificationSettings()))
        assertFalse(store.isMuted(channel))
    }

    @Test
    fun `only those allowed to post can write in a channel`() {
        val channel = add(Samples.chat(Samples.CHANNEL, "Новости", TdApi.ChatTypeSupergroup(200, true), 1))
        fun become(status: TdApi.ChatMemberStatus) = store.apply(TdApi.UpdateSupergroup(TdApi.Supergroup().apply { id = 200; this.status = status }))
        assertFalse(store.canWrite(channel))
        become(TdApi.ChatMemberStatusMember(0))
        assertFalse(store.canWrite(channel))
        become(TdApi.ChatMemberStatusAdministrator(false, TdApi.ChatAdministratorRights()))
        assertFalse(store.canWrite(channel))
        become(TdApi.ChatMemberStatusCreator())
        assertTrue(store.canWrite(channel))
    }

    @Test
    fun `a member writes in a group unless the group forbids it`() {
        val group = add(Samples.chat(Samples.GROUP, "Дача", TdApi.ChatTypeSupergroup(100, false), 1))
        store.apply(TdApi.UpdateSupergroup(TdApi.Supergroup().apply { id = 100; status = TdApi.ChatMemberStatusMember(0) }))
        assertTrue(store.canWrite(group))
        store.apply(TdApi.UpdateChatPermissions(Samples.GROUP, TdApi.ChatPermissions()))
        assertFalse(store.canWrite(group))
        store.apply(TdApi.UpdateSupergroup(TdApi.Supergroup().apply { id = 100; status = TdApi.ChatMemberStatusLeft() }))
        assertFalse(store.canWrite(group))
    }
}
