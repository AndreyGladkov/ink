package io.github.andreygladkov.inkchats

import android.app.Activity
import android.os.Looper
import android.view.ViewGroup
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.ConversationRow
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.search.SearchActivity
import io.github.andreygladkov.inkchats.search.Snippet
import org.drinkless.tdlib.TdApi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestChatsApp::class, qualifiers = A9_QUALIFIERS)
class SearchTest {
    private val telegram = TestChatsApp.connected()

    init {
        telegram.update(TdApi.UpdateUser(Samples.user(Samples.ANNA, "Анна")))
        telegram.update(TdApi.UpdateNewChat(Samples.privateChat()))
        telegram.update(TdApi.UpdateSupergroup(TdApi.Supergroup().apply { id = 200; status = TdApi.ChatMemberStatusLeft() }))
        telegram.update(TdApi.UpdateNewChat(Samples.chat(Samples.CHANNEL, "Дача и сад", TdApi.ChatTypeSupergroup(200, true), 0)))
        telegram.authorize(TdApi.AuthorizationStateReady())
    }

    private fun open(chatId: Long = 0) = Robolectric.buildActivity(SearchActivity::class.java, SearchActivity.intent(TestChatsApp.get(), chatId)).setup().get()

    private fun Activity.type(text: String): ViewGroup {
        val root = contentRoot(this)
        root.find<InkEditText>().single().setText(text)
        settle(root)
        return root
    }

    private fun settle(root: ViewGroup) = repeat(3) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        render(root)
    }

    private fun ViewGroup.rows() = find<ConversationRow>().map { it.title.title to it.preview.text.toString() }

    private fun ViewGroup.texts() = find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun found(messages: List<TdApi.Message>, next: String = "") = TdApi.FoundMessages(messages.size, messages.toTypedArray(), next)

    @Test
    fun `chats, public channels and messages are found and opened`() {
        telegram.answer = {
            when (it) {
                is TdApi.SearchChats -> TdApi.Chats(1, longArrayOf(Samples.ANNA))
                is TdApi.SearchPublicChats -> TdApi.Chats(2, longArrayOf(Samples.ANNA, Samples.CHANNEL))
                is TdApi.SearchMessages -> found(listOf(Samples.text(7, Samples.ANNA, "Едем на дачу")))
                else -> null
            }
        }
        val activity = open()
        val root = activity.type("дача")
        assertEquals(listOf("Анна" to "", "Дача и сад" to "", "Анна" to "Едем на дачу"), root.rows())
        assertTrue(root.texts().containsAll(listOf("Чаты", "Все пользователи и каналы", "Сообщения")))
        assertDrawnBlackAndWhite(root)
        root.find<ConversationRow>().last().performClick()
        val opened = shadowOf(activity).nextStartedActivity
        assertEquals(ChatActivity::class.java.name, opened.component?.className)
        assertEquals(Samples.ANNA to 7L, opened.getLongExtra("chat_id", 0) to opened.getLongExtra("message_id", 0))
    }

    @Test
    fun `more messages come as the pages are turned`() {
        fun part(ids: LongRange) = ids.map { Samples.text(it, Samples.ANNA, "дача $it") }
        telegram.answer = {
            when (it) {
                is TdApi.SearchMessages -> if (it.offset.isEmpty()) found(part(1L..50L), "next") else found(part(51L..60L))
                else -> null
            }
        }
        val root = open().type("дача")
        val list = root.find<InkPagedList>().single()
        assertEquals(1, telegram.sent<TdApi.SearchMessages>().size)
        val seen = root.rows().toMutableSet()
        repeat(12) {
            list.turnPage(1)
            settle(root)
            seen += root.rows()
        }
        assertEquals(listOf("", "next"), telegram.sent<TdApi.SearchMessages>().map { it.offset })
        assertEquals(60, seen.size)
    }

    @Test
    fun `one chat is searched alone, and nothing found is said`() {
        telegram.answer = { if (it is TdApi.SearchChatMessages) TdApi.FoundChatMessages(0, arrayOf(), 0) else null }
        val root = open(Samples.ANNA).type("дача")
        assertEquals(Samples.ANNA, telegram.sent<TdApi.SearchChatMessages>().single().chatId)
        assertTrue(telegram.sent<TdApi.SearchMessages>().isEmpty() && telegram.sent<TdApi.SearchChats>().isEmpty())
        assertTrue("Ничего не найдено" in root.texts())
    }

    @Test
    fun `an answer to words typed before is dropped`() {
        var late: ((TdApi.Object) -> Unit)? = null
        telegram.hold = { query, onResult -> (query is TdApi.SearchMessages && query.query == "дом").also { if (it) late = onResult } }
        telegram.answer = { if (it is TdApi.SearchMessages) found(listOf(Samples.text(2, Samples.ANNA, "Дача"))) else null }
        val activity = open()
        activity.type("дом")
        val root = activity.type("дача")
        late!!(found(listOf(Samples.text(1, Samples.ANNA, "Дом"))))
        settle(root)
        assertEquals(listOf("Дача"), root.rows().map { it.second })
    }

    @Test
    fun `a long message is shown from the words found`() {
        assertEquals("коротко о даче", Snippet.around("коротко\nо даче", "даче"))
        assertEquals("…долгого вступления речь о даче", Snippet.around("После очень и очень долгого вступления речь о даче", "речь"))
    }

    @Test
    fun `a channel found is joined from its page`() {
        telegram.answer = { if (it is TdApi.GetChatHistory) Samples.history(it, listOf(Samples.text(1, Samples.CHANNEL, "Пост"))) else null }
        val root = contentRoot(Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(TestChatsApp.get(), Samples.CHANNEL)).setup().get())
        settle(root)
        val join = root.find<InkButton>().single { it.isShown && it.text.toString() == "Вступить" }
        join.performClick()
        assertEquals(Samples.CHANNEL, telegram.sent<TdApi.JoinChat>().single().chatId)
        telegram.update(TdApi.UpdateSupergroup(TdApi.Supergroup().apply { id = 200; status = TdApi.ChatMemberStatusMember(0) }))
        settle(root)
        assertFalse(join.isShown)
    }

    @Test
    fun `chats on the phone are shown while the server is silent, and old results are not`() {
        telegram.answer = { if (it is TdApi.SearchMessages) found(listOf(Samples.text(1, Samples.ANNA, "Дом"))) else null }
        val activity = open()
        assertEquals(1, activity.type("дом").rows().size)
        telegram.hold = { query, _ -> query is TdApi.SearchMessages || query is TdApi.SearchPublicChats }
        telegram.answer = { if (it is TdApi.SearchChats && it.query == "анна") TdApi.Chats(1, longArrayOf(Samples.ANNA)) else null }
        assertEquals(listOf("Анна" to ""), activity.type("анна").rows())
        val root = activity.type("нет такого")
        assertTrue(root.rows().isEmpty())
        assertTrue("Загрузка…" in root.texts(), root.texts().toString())
    }

    @Test
    fun `a chat offers its search as soon as it is shown`() {
        telegram.answer = { if (it is TdApi.GetChatHistory) Samples.history(it, listOf(Samples.text(1, Samples.ANNA, "Привет"))) else null }
        val activity = Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(TestChatsApp.get(), Samples.ANNA)).setup().get()
        val search = contentRoot(activity).find<InkButton>().single { it.isShown && it.contentDescription == "Поиск в чате" }
        search.performClick()
        val opened = shadowOf(activity).nextStartedActivity
        assertEquals(SearchActivity::class.java.name to Samples.ANNA, opened.component?.className to opened.getLongExtra("chat", 0))
    }

    @Test
    fun `a failed search is not called an empty one`() {
        telegram.answer = { if (it is TdApi.SearchChatMessages) TdApi.Error(500, "Request aborted") else null }
        val texts = open(Samples.ANNA).type("дача").texts()
        assertTrue("Request aborted" in texts && "Ничего не найдено" !in texts, texts.toString())
    }

    @Test
    fun `a secret chat is searched on the phone`() {
        val secret = 77L
        telegram.update(TdApi.UpdateNewChat(Samples.chat(secret, "Анна", TdApi.ChatTypeSecret(7, Samples.ANNA), 3)))
        telegram.answer = { if (it is TdApi.SearchSecretMessages) found(listOf(Samples.text(7, secret, "Едем на дачу"))) else null }
        assertEquals(listOf("Едем на дачу"), open(secret).type("дача").rows().map { it.second })
        assertTrue(telegram.sent<TdApi.SearchChatMessages>().isEmpty())
    }

    @Test
    fun `more messages are asked for again after an error`() {
        fun part(ids: LongRange) = ids.map { Samples.text(it, Samples.ANNA, "дача $it") }
        var isBroken = true
        telegram.answer = {
            if (it !is TdApi.SearchMessages) null
            else if (it.offset.isEmpty()) found(part(1L..50L), "next")
            else if (isBroken) TdApi.Error(500, "Request aborted")
            else found(part(51L..60L))
        }
        val root = open().type("дача")
        val list = root.find<InkPagedList>().single()
        repeat(12) { list.turnPage(1) }
        settle(root)
        isBroken = false
        repeat(3) { settle(root) }
        val seen = root.rows().toMutableSet()
        repeat(12) {
            list.turnPage(1)
            settle(root)
            seen += root.rows()
        }
        assertTrue("Анна" to "дача 60" in seen, seen.toString())
    }
}
