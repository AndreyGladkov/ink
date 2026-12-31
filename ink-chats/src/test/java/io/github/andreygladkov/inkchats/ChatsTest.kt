package io.github.andreygladkov.inkchats

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipboardManager
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.letQuestionBeRead
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.openMenu
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.BubbleView
import io.github.andreygladkov.ink.ui.ConversationRow
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.chats.MainActivity
import io.github.andreygladkov.inkchats.login.LoginActivity
import io.github.andreygladkov.inkchats.notify.DismissReceiver
import io.github.andreygladkov.inkchats.service.ConnectionService
import io.github.andreygladkov.inkchats.settings.SettingsActivity
import org.drinkless.tdlib.TdApi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestChatsApp::class, qualifiers = A9_QUALIFIERS)
class ChatsTest {
    private val telegram = TestChatsApp.connected()
    private val notifications = TestChatsApp.get().getSystemService(NotificationManager::class.java)

    private fun settle(root: ViewGroup, width: Int = 824, height: Int = 1648) {
        repeat(3) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            render(root, width, height)
        }
    }

    private fun logIn(chat: TdApi.Chat = Samples.privateChat()) {
        telegram.update(TdApi.UpdateUser(Samples.user(Samples.ANNA, "Анна")))
        telegram.update(TdApi.UpdateNewChat(chat))
        telegram.authorize(TdApi.AuthorizationStateReady())
    }

    private fun serve(vararg stored: TdApi.Message) {
        telegram.answer = { query ->
            when (query) {
                is TdApi.GetChatHistory -> Samples.history(query, stored.toList())
                is TdApi.GetMessage -> stored.find { it.id == query.messageId } ?: TdApi.Error(404, "Not Found")
                is TdApi.GetChat -> TestChatsApp.get().session.chats.chat(query.chatId)
                else -> null
            }
        }
    }

    private fun openChat(id: Long = Samples.ANNA): ActivityController<ChatActivity> =
        Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(TestChatsApp.get(), id)).setup()

    private fun View.bubbles() = find<BubbleView>().map { it.text.toString() }

    private fun View.texts() = find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    @Test
    fun `the list shows unread chats bold and reorders itself on a new message`() {
        logIn(Samples.privateChat(order = 5, last = Samples.text(1, Samples.ANNA, "Привет"), unread = 2))
        telegram.update(TdApi.UpdateNewChat(Samples.chat(12, "Борис", TdApi.ChatTypePrivate(12), 9, Samples.text(2, 12, "Ок", isOutgoing = true))))
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        settle(root)
        fun rows() = root.find<ConversationRow>().map { Triple(it.title.title, it.preview.text.toString(), it.isUnread) }
        assertEquals(listOf(Triple("Борис", "Я: Ок", false), Triple("Анна", "Привет", true)), rows())

        val message = Samples.text(3, Samples.ANNA, "Ты где?")
        telegram.update(TdApi.UpdateChatLastMessage(Samples.ANNA, message, arrayOf(TdApi.ChatPosition(TdApi.ChatListMain(), 10, false, null))))
        settle(root)
        assertEquals(listOf("Ты где?", "Я: Ок"), rows().map { it.second })
        assertDrawnBlackAndWhite(root)
    }

    @Test
    fun `without a login the list gives way to it`() {
        telegram.authorize(TdApi.AuthorizationStateWaitPhoneNumber())
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals(LoginActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `a lost connection is named only after it has lasted`() {
        logIn()
        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateReady()))
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        settle(root)
        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateConnectingToProxy()))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertFalse("Подключение к прокси…" in root.texts())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertTrue("Подключение к прокси…" in root.texts())
        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateReady()))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Подключение к прокси…" in root.texts())
    }

    private fun checkShieldMovesNothing(width: Int, height: Int) {
        logIn()
        (1L..40L).forEach { telegram.update(TdApi.UpdateNewChat(Samples.chat(1000 + it, "Чат $it", TdApi.ChatTypePrivate(1000 + it), it))) }
        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateReady()))
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        fun places() = root.find<InkButton>().filter { it.isShown && it.contentDescription != "Есть связь через прокси" && it.contentDescription != null }
            .associate { it.contentDescription.toString() to it.boundsIn(root) }
        settle(root, width, height)
        root.find<InkPagedList>().single().turnPage(1)
        settle(root, width, height)
        val before = places()
        assertTrue("Следующая страница" in before && "Предыдущая страница" in before, before.keys.toString())
        telegram.update(TdApi.UpdateOption("enabled_proxy_id", TdApi.OptionValueInteger(3)))
        settle(root, width, height)
        assertEquals(before, places())
        val shield = root.button("Есть связь через прокси")!!.boundsIn(root)
        val tabs = root.find<InkTabBar<*>>().first().boundsIn(root)
        assertTrue(shield.width() == shield.height() && shield.width() > 0 && shield.right <= root.width && shield.bottom <= tabs.top, "$shield $tabs")
    }

    private fun View.boundsIn(root: ViewGroup) = android.graphics.Rect(0, 0, width, height).also { root.offsetDescendantRectToMyCoords(this, it) }

    @Test
    fun `the shield of the proxy floats over the chats and moves nothing`() = checkShieldMovesNothing(824, 1648)

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `the shield finds its place on a small screen too`() = checkShieldMovesNothing(SMALL_WIDTH, SMALL_HEIGHT)

    @Test
    fun `a shield says that a proxy is on and whether it works`() {
        logIn()
        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateReady()))
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        fun shield(): String? {
            settle(root)
            return root.find<InkButton>().filter { it.isShown }.map { it.contentDescription?.toString() }.singleOrNull { it?.endsWith("через прокси") == true }
        }
        assertEquals(null, shield())
        telegram.update(TdApi.UpdateOption("enabled_proxy_id", TdApi.OptionValueInteger(3)))
        assertEquals("Есть связь через прокси", shield())
        assertDrawnBlackAndWhite(root)
        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateConnectingToProxy()))
        assertEquals("Нет связи через прокси", shield())
        telegram.update(TdApi.UpdateOption("enabled_proxy_id", TdApi.OptionValueEmpty()))
        assertEquals(null, shield())
    }

    @Test
    fun `the connection is named above the chats and leaves the tabs in place`() {
        logIn()
        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateReady()))
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        settle(root)
        val tabs = root.find<InkTabBar<*>>().first()
        val tabsTop = tabs.topIn(root)
        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateConnecting()))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        settle(root)
        val connection = root.find<InkButton>().first { it.text.toString() == "Подключение…" }
        val list = root.find<InkPagedList>().first()
        assertTrue(connection.height > 0)
        assertTrue(connection.topIn(root) + connection.height <= list.topIn(root))
        assertEquals(tabsTop, tabs.topIn(root))
    }

    private fun View.topIn(root: View): Int = if (this === root) 0 else top + (parent as View).topIn(root)

    @Test
    fun `a chat opens on the first unread message and reads only what is shown`() {
        logIn(Samples.privateChat(unread = 60).apply { lastReadInboxMessageId = 40 })
        serve(*(1L..100L).map { Samples.text(it, Samples.ANNA, "Сообщение $it") }.toTypedArray())
        val root = contentRoot(openChat().get())
        settle(root)
        assertTrue("Сообщение 41" in root.bubbles(), root.bubbles().toString())
        assertFalse("Сообщение 100" in root.bubbles())
        val read = telegram.sent<TdApi.ViewMessages>().flatMap { it.messageIds.toList() }
        assertTrue(41L in read && 100L !in read && read.all { it > 40 }, read.toString())
    }

    @Test
    fun `a scrolling chat reads only the messages scrolled to`() {
        TestChatsApp.get().inkPrefs().edit().putBoolean(InkPagedList.PREF_SCROLL, true).commit()
        logIn(Samples.privateChat(unread = 60).apply { lastReadInboxMessageId = 40 })
        serve(*(1L..100L).map { Samples.text(it, Samples.ANNA, "Сообщение $it") }.toTypedArray())
        settle(contentRoot(openChat().get()))
        val read = telegram.sent<TdApi.ViewMessages>().flatMap { it.messageIds.toList() }
        assertTrue(41L in read && 100L !in read, read.toString())
    }

    @Test
    fun `paging up loads older messages without moving the page`() {
        logIn()
        serve(*(1L..200L).map { Samples.text(it, Samples.ANNA, "Сообщение $it") }.toTypedArray())
        val root = contentRoot(openChat().get())
        settle(root)
        assertTrue("Сообщение 200" in root.bubbles())
        val list = root.find<InkPagedList>().single()
        repeat(60) {
            val before = root.bubbles()
            settle(root)
            assertEquals(before, root.bubbles())
            list.turnPage(1)
        }
        settle(root)
        assertTrue("Сообщение 1" in root.bubbles(), root.bubbles().toString())
    }

    @Test
    fun `a message is sent, waits, and is then marked delivered and read`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет"))
        val root = contentRoot(openChat().get())
        settle(root)
        root.find<InkEditText>().single().setText(" Иду ")
        root.find<InkButton>().single { it.isShown && it.contentDescription == "Отправить" }.performClick()
        val content = telegram.sent<TdApi.SendMessage>().single().inputMessageContent as TdApi.InputMessageText
        assertEquals("Иду", content.text.text)
        assertEquals("", root.find<InkEditText>().single().text.toString())

        telegram.update(TdApi.UpdateNewMessage(Samples.text(900, Samples.ANNA, "Иду", isOutgoing = true, minute = 2).apply { sendingState = TdApi.MessageSendingStatePending(1) }))
        settle(root)
        assertTrue("Отправляется…" in root.texts())
        telegram.update(TdApi.UpdateMessageSendSucceeded(Samples.text(2, Samples.ANNA, "Иду", isOutgoing = true), 900))
        settle(root)
        assertEquals(listOf("Привет", "Иду"), root.bubbles())
        assertTrue(root.texts().any { it.endsWith(" ✓") })
        telegram.update(TdApi.UpdateChatReadOutbox(Samples.ANNA, 2))
        settle(root)
        assertTrue(root.texts().any { it.endsWith(" ✓✓") })
        assertDrawnBlackAndWhite(root)
    }

    @Test
    fun `an unsent text is kept as a draft`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет"))
        val controller = openChat()
        val root = contentRoot(controller.get())
        settle(root)
        root.find<InkEditText>().single().setText("Завтра")
        controller.pause()
        val draft = telegram.sent<TdApi.SetChatDraftMessage>().single().draftMessage!!
        assertEquals("Завтра", (draft.content as TdApi.DraftMessageContentText).text.text)
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `a channel on a small screen shows posts and no field to write in`() {
        logIn(Samples.chat(Samples.CHANNEL, "Новости", TdApi.ChatTypeSupergroup(200, true), 5))
        val link = TdApi.FormattedText("Читать тут", arrayOf(TdApi.TextEntity(7, 3, TdApi.TextEntityTypeTextUrl("https://example.com/"))))
        serve(Samples.photo(1, Samples.CHANNEL, link))
        val root = contentRoot(openChat(Samples.CHANNEL).get())
        settle(root, SMALL_WIDTH, SMALL_HEIGHT)
        assertEquals(listOf("Читать тут"), root.bubbles())
        assertTrue(root.find<BubbleView>().single().isClickable)
        assertFalse(root.find<InkEditText>().single().isShown)
        assertDrawnBlackAndWhite(root)
    }

    @Test
    fun `a chat is closed as many times as it was opened`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет"))
        openChat().apply { settle(contentRoot(get())) }.pause().resume().pause()
        assertEquals(2 to 2, telegram.sent<TdApi.OpenChat>().size to telegram.sent<TdApi.CloseChat>().size)
    }

    @Test
    fun `a draft from another device is taken and not erased`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет"))
        val controller = openChat()
        val root = contentRoot(controller.get())
        settle(root)
        val draft = TdApi.DraftMessage(null, 1, TdApi.DraftMessageContentText(TdApi.FormattedText("С ноутбука", emptyArray()), null), 0, null)
        telegram.update(TdApi.UpdateChatDraftMessage(Samples.ANNA, draft, arrayOf()))
        assertEquals("С ноутбука", root.find<InkEditText>().single().text.toString())
        controller.pause()
        assertTrue(telegram.sent<TdApi.SetChatDraftMessage>().isEmpty())
    }

    @Test
    fun `messages missed while the chat was closed are loaded, and it opens on the first of them`() {
        logIn()
        serve(*(1L..50L).map { Samples.text(it, Samples.ANNA, "Сообщение $it") }.toTypedArray())
        val controller = openChat()
        val root = contentRoot(controller.get())
        settle(root)
        controller.pause()
        serve(*(1L..200L).map { Samples.text(it, Samples.ANNA, "Сообщение $it") }.toTypedArray())
        telegram.update(TdApi.UpdateNewMessage(Samples.text(200, Samples.ANNA, "Сообщение 200")))
        telegram.update(TdApi.UpdateChatReadInbox(Samples.ANNA, 50, 150))
        settle(root)
        controller.resume()
        settle(root)
        assertTrue("Сообщение 51" in root.bubbles(), root.bubbles().toString())
        val list = root.find<InkPagedList>().single()
        val seen = root.bubbles().toMutableSet()
        repeat(40) {
            list.turnPage(-1)
            settle(root)
            seen += root.bubbles()
        }
        val turned = (51..200).filter { "Сообщение $it" !in seen }
        assertTrue(turned.isEmpty(), turned.toString())
    }

    @Test
    fun `a message that cannot be sent again gives its text back`() {
        logIn()
        serve(Samples.failed(Samples.text(1, Samples.ANNA, "Привет", isOutgoing = true), canRetry = false, reason = "USER_BLOCKED"))
        val root = contentRoot(openChat().get())
        settle(root)
        root.find<InkButton>().single { it.text.toString() == "Не отправлено: USER_BLOCKED. Вернуть в поле ввода" }.performClick()
        assertEquals("Привет", root.find<InkEditText>().single().text.toString())
        assertEquals(listOf(1L), telegram.sent<TdApi.DeleteMessages>().single().messageIds.toList())
    }

    @Test
    fun `a message that fails again is said so`() {
        logIn()
        serve(Samples.failed(Samples.text(1, Samples.ANNA, "Привет", isOutgoing = true), canRetry = true, reason = "Timeout"))
        val root = contentRoot(openChat().get())
        settle(root)
        root.find<InkButton>().single { it.text.startsWith("Не отправлено") }.performClick()
        assertEquals(1, telegram.sent<TdApi.ResendMessages>().size)
        assertEquals("Снова не отправилось. Попробуйте позже", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `a link is opened with the scheme it lacks`() {
        fun url(text: String) = MessageLabels(TestChatsApp.get()).body(TdApi.MessageText(TdApi.FormattedText(text, arrayOf(TdApi.TextEntity(0, text.length, TdApi.TextEntityTypeUrl()))), null, null)).links.single().url
        assertEquals("https://web.archive.org/web/2020/https://example.com", url("web.archive.org/web/2020/https://example.com"))
        assertEquals("tg://resolve?domain=a", url("tg://resolve?domain=a"))
    }

    @Test
    fun `a notification without a preview hides the words`() {
        logIn()
        notify(listOf(notified(1, "Секрет").apply { (type as TdApi.NotificationTypeNewMessage).showPreview = false }))
        assertEquals(listOf("Новое сообщение"), shownTexts())
    }

    @Test
    fun `a dismissal made before TDLib is ready waits for it`() {
        telegram.authorize(TdApi.AuthorizationStateWaitTdlibParameters())
        DismissReceiver.intent(TestChatsApp.get(), 3, 2).send()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(telegram.sent<TdApi.RemoveNotificationGroup>().isEmpty())
        telegram.authorize(TdApi.AuthorizationStateReady())
        assertEquals(3, telegram.sent<TdApi.RemoveNotificationGroup>().single().notificationGroupId)
    }

    private fun numbered(ids: LongRange) = ids.map { Samples.text(it, Samples.ANNA, "Сообщение $it") }.toTypedArray()

    private fun allow(change: TdApi.MessageProperties.() -> Unit) {
        val before = telegram.answer
        telegram.answer = { if (it is TdApi.GetMessageProperties) TdApi.MessageProperties().apply(change) else before(it) }
    }

    private fun View.hold(text: String) = find<BubbleView>().single { it.text.toString() == text }.performLongClick()

    private fun View.button(name: String) = find<InkButton>().singleOrNull { it.isShown && it.contentDescription == name }

    @Test
    fun `a held message is answered`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Во сколько?"), Samples.text(2, Samples.ANNA, "Завтра"))
        allow { canBeReplied = true }
        val activity = openChat().get()
        val root = contentRoot(activity)
        settle(root)
        root.hold("Во сколько?")
        assertEquals(listOf("Во сколько?"), root.find<BubbleView>().filter { it.isHighlighted }.map { it.text.toString() })
        assertDrawnBlackAndWhite(root)
        root.button("Ответить")!!.performClick()
        settle(root)
        assertTrue("↩ Анна: Во сколько?" in root.texts())
        assertTrue(root.find<BubbleView>().none { it.isHighlighted })
        root.find<InkEditText>().single().setText("В семь")
        root.button("Отправить")!!.performClick()
        assertEquals(1L, (telegram.sent<TdApi.SendMessage>().single().replyTo as TdApi.InputMessageReplyToMessage).messageId)
        assertFalse(root.texts().any { it.startsWith("↩") })
    }

    @Test
    fun `a held message is copied, and back only leaves the choice`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Адрес: Лесная, 5").apply { canBeSaved = true })
        val activity = openChat().get()
        val root = contentRoot(activity)
        settle(root)
        root.hold("Адрес: Лесная, 5")
        assertEquals(null, root.button("Ответить"))
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertFalse(activity.isFinishing)
        assertTrue(root.find<InkEditText>().single().isShown)
        root.hold("Адрес: Лесная, 5")
        root.button("Копировать")!!.performClick()
        val clip = TestChatsApp.get().getSystemService(ClipboardManager::class.java).primaryClip!!
        assertEquals("Адрес: Лесная, 5", clip.getItemAt(0).text.toString())
    }

    @Test
    fun `a message is deleted for everyone only when asked twice`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет").apply { canBeSaved = true })
        allow {
            canBeDeletedForAllUsers = true
            canBeDeletedOnlyForSelf = true
        }
        val root = contentRoot(openChat().get())
        settle(root)
        root.hold("Привет")
        val item = root.menuItem("Удалить у всех")
        item.performClick()
        assertTrue(telegram.sent<TdApi.DeleteMessages>().isEmpty())
        letQuestionBeRead()
        item.performClick()
        assertTrue(telegram.sent<TdApi.DeleteMessages>().single().revoke)
    }

    private fun letDelete(chat: TdApi.Chat, forSelf: Boolean, forAll: Boolean) {
        chat.canBeDeletedOnlyForSelf = forSelf
        chat.canBeDeletedForAllUsers = forAll
        val before = telegram.answer
        telegram.answer = { if (it is TdApi.GetChat) chat else before(it) }
    }

    private val removals = setOf("Очистить переписку", "Удалить чат у меня", "Удалить чат у обоих")

    @Test
    fun `a conversation is cleared only when asked twice, and the chat stays open`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет"))
        letDelete(Samples.privateChat(), forSelf = true, forAll = true)
        val activity = openChat().get()
        val root = contentRoot(activity)
        settle(root)
        assertTrue("Привет" in root.bubbles())
        val clear = root.menuItem("Очистить переписку")
        clear.performClick()
        assertTrue(telegram.sent<TdApi.DeleteChatHistory>().isEmpty())
        serve()
        letQuestionBeRead()
        clear.performClick()
        settle(root)
        val sent = telegram.sent<TdApi.DeleteChatHistory>().single()
        assertFalse(sent.removeFromChatList || sent.revoke)
        assertFalse(activity.isFinishing)
        assertTrue(root.bubbles().isEmpty())
    }

    @Test
    fun `a chat is deleted for both without leaving a draft behind`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет"))
        letDelete(Samples.privateChat(), forSelf = true, forAll = true)
        val opened = openChat()
        val root = contentRoot(opened.get())
        settle(root)
        root.find<InkEditText>().single().setText("Недописанное")
        val delete = root.menuItem("Удалить чат у обоих")
        delete.performClick()
        letQuestionBeRead()
        delete.performClick()
        settle(root)
        val sent = telegram.sent<TdApi.DeleteChatHistory>().single()
        assertTrue(sent.removeFromChatList && sent.revoke)
        assertTrue(opened.get().isFinishing)
        opened.pause()
        assertTrue(telegram.sent<TdApi.SetChatDraftMessage>().isEmpty())
    }

    private fun written(text: String) = TdApi.DraftMessage(null, 1, TdApi.DraftMessageContentText(TdApi.FormattedText(text, emptyArray()), null), 0, null)

    private fun drafts() = telegram.sent<TdApi.SetChatDraftMessage>().map { (it.draftMessage?.content as? TdApi.DraftMessageContentText)?.text?.text }

    @Test
    fun `a saved draft goes before its chat, and leaving before the answer writes no new one`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет"))
        telegram.update(TdApi.UpdateChatDraftMessage(Samples.ANNA, written("Старое"), emptyArray()))
        letDelete(Samples.privateChat(), forSelf = true, forAll = true)
        var refuse: (TdApi.Object) -> Unit = {}
        telegram.hold = { query, onResult -> (query is TdApi.DeleteChatHistory).also { if (it) refuse = onResult } }
        val opened = openChat()
        val root = contentRoot(opened.get())
        settle(root)
        root.find<InkEditText>().single().setText("Новое")
        val delete = root.menuItem("Удалить чат у меня")
        delete.performClick()
        letQuestionBeRead()
        delete.performClick()
        assertTrue(telegram.sent.indexOfFirst { it is TdApi.SetChatDraftMessage } < telegram.sent.indexOfFirst { it is TdApi.DeleteChatHistory })
        telegram.update(TdApi.UpdateChatDraftMessage(Samples.ANNA, null, emptyArray()))
        opened.pause()
        assertEquals(listOf<String?>(null), drafts())
        refuse(TdApi.Error(400, "CHAT_FORBIDDEN"))
        assertEquals(listOf(null, "Новое"), drafts())
    }

    @Test
    fun `a chat that may not be deleted stays, and tells why`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет"))
        letDelete(Samples.privateChat(), forSelf = true, forAll = false)
        val before = telegram.answer
        telegram.answer = { if (it is TdApi.DeleteChatHistory) TdApi.Error(400, "CHAT_FORBIDDEN") else before(it) }
        val activity = openChat().get()
        val root = contentRoot(activity)
        settle(root)
        assertEquals(removals - "Удалить чат у обоих", root.openMenu().map { it.text.toString() }.filter { it in removals }.toSet())
        val delete = root.menuItem("Удалить чат у меня")
        delete.performClick()
        letQuestionBeRead()
        delete.performClick()
        settle(root)
        assertFalse(activity.isFinishing)
        assertEquals("CHAT_FORBIDDEN", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `a group is never offered to be deleted for everyone`() {
        logIn()
        serve(Samples.text(1, Samples.ANNA, "Привет"))
        letDelete(Samples.chat(Samples.ANNA, "Группа", TdApi.ChatTypeBasicGroup(5), 5), forSelf = true, forAll = true)
        val root = contentRoot(openChat().get())
        settle(root)
        assertEquals(setOf("Очистить переписку"), root.openMenu().map { it.text.toString() }.filter { it in removals }.toSet())
    }

    @Test
    fun `an answer names what it answers and leads to it, and the newest are one tap away`() {
        logIn()
        val answer = Samples.text(300, Samples.ANNA, "Да").apply { replyTo = TdApi.MessageReplyToMessage().apply { chatId = Samples.ANNA; messageId = 20 } }
        serve(*numbered(1L..299L), answer)
        val root = contentRoot(openChat().get())
        settle(root)
        val line = root.find<InkTextView>().single { it.text.toString() == "↩ Анна: Сообщение 20" }
        line.performClick()
        settle(root)
        assertTrue("Сообщение 20" in root.bubbles(), root.bubbles().toString())
        assertEquals(listOf("Сообщение 20"), root.find<BubbleView>().filter { it.isHighlighted }.map { it.text.toString() })
        assertFalse("Да" in root.bubbles())
        root.menuItem("К последним сообщениям").performClick()
        settle(root)
        assertTrue("Да" in root.bubbles(), root.bubbles().toString())
    }

    @Test
    fun `reading on from an old message reaches the newest without a gap`() {
        logIn()
        serve(*numbered(1L..200L))
        val root = contentRoot(Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(TestChatsApp.get(), Samples.ANNA, 30)).setup().get())
        settle(root)
        assertTrue("Сообщение 30" in root.bubbles(), root.bubbles().toString())
        val list = root.find<InkPagedList>().single()
        val seen = root.bubbles().toMutableSet()
        repeat(60) {
            list.turnPage(-1)
            settle(root)
            seen += root.bubbles()
        }
        val missed = (30..200).filter { "Сообщение $it" !in seen }
        assertTrue(missed.isEmpty(), missed.toString())
    }

    @Test
    fun `a message that is gone opens the newest instead`() {
        logIn()
        serve(*numbered(1L..5L))
        val root = contentRoot(Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(TestChatsApp.get(), Samples.ANNA, 77)).setup().get())
        settle(root)
        assertEquals("Этого сообщения уже нет", ShadowToast.getTextOfLatestToast())
        assertTrue("Сообщение 5" in root.bubbles())
    }

    private fun notified(id: Int, text: String) = TdApi.Notification(id, 1_766_739_600, false, TdApi.NotificationTypeNewMessage(Samples.text(id.toLong(), Samples.ANNA, text), true))

    private fun notify(added: List<TdApi.Notification>, removed: IntArray = intArrayOf()) = telegram.update(
        TdApi.UpdateNotificationGroup(3, TdApi.NotificationGroupTypeMessages(), Samples.ANNA, Samples.ANNA, -1, added.size, added.toTypedArray(), removed))

    private fun shownTexts() = notifications.activeNotifications.filter { it.tag == "chat" }.flatMap { shown ->
        shown.notification.extras.getParcelableArray(Notification.EXTRA_MESSAGES).orEmpty().map { (it as android.os.Bundle).getCharSequence("text").toString() }
    }

    @Test
    fun `a notification gathers a chat's messages and goes when they are read elsewhere`() {
        logIn()
        notify(listOf(notified(1, "Привет")))
        notify(listOf(notified(2, "Ты где?")))
        assertEquals(listOf("Привет", "Ты где?"), shownTexts())
        notify(emptyList(), intArrayOf(1, 2))
        assertEquals(emptyList(), shownTexts())
    }

    @Test
    fun `a dismissed notification is dismissed in TDLib too`() {
        logIn()
        notify(listOf(notified(1, "Привет"), notified(2, "Ты где?")))
        notifications.activeNotifications.single { it.tag == "chat" }.notification.deleteIntent.send()
        shadowOf(Looper.getMainLooper()).idle()
        val removed = telegram.sent<TdApi.RemoveNotificationGroup>().single()
        assertEquals(3 to 2, removed.notificationGroupId to removed.maxNotificationId)
    }

    @Test
    fun `the background connection starts after a login and not after leaving the account`() {
        val app = TestChatsApp.get()
        assertFalse(ConnectionService.isWanted(app))
        logIn()
        assertTrue(ConnectionService.isWanted(app))
        telegram.authorize(TdApi.AuthorizationStateLoggingOut())
        assertFalse(ConnectionService.isWanted(app))
        telegram.authorize(TdApi.AuthorizationStateClosed())
        assertEquals(2, app.connections.size)
        assertTrue(app.session.chats.mainList().isEmpty())
    }

    @Test
    fun `the notification of the connection can be hidden from the settings until it is`() {
        logIn()
        val label = "Скрыть «Жду сообщений»"
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val root = contentRoot(controller.get())
        settle(root)
        root.find<InkButton>().single { it.text.toString() == label }.performClick()
        val opened = shadowOf(controller.get()).nextStartedActivity
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS to "connection", opened.action to opened.getStringExtra(Settings.EXTRA_CHANNEL_ID))

        notifications.createNotificationChannel(NotificationChannel("connection", "", NotificationManager.IMPORTANCE_NONE))
        controller.pause().resume()
        settle(root)
        assertTrue(root.find<InkButton>().none { it.text.toString() == label })
    }

    private fun openAt(messageId: Long) = contentRoot(Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(TestChatsApp.get(), Samples.ANNA, messageId)).setup().get())

    @Test
    fun `a message that comes while an old one is being found leaves no hole`() {
        logIn()
        val stored = numbered(1L..200L).toMutableList()
        serve(*stored.toTypedArray())
        var late: (() -> Unit)? = null
        telegram.hold = { query, onResult ->
            (query is TdApi.GetChatHistory && late == null).also { if (it) late = { onResult(Samples.history(query as TdApi.GetChatHistory, stored)) } }
        }
        val root = openAt(30)
        val newest = Samples.text(201, Samples.ANNA, "Сообщение 201")
        serve(*stored.toTypedArray(), newest)
        telegram.update(TdApi.UpdateNewMessage(newest))
        telegram.update(TdApi.UpdateChatLastMessage(Samples.ANNA, newest, emptyArray()))
        late!!()
        settle(root)
        assertFalse("Сообщение 201" in root.bubbles())
        val list = root.find<InkPagedList>().single()
        val seen = root.bubbles().toMutableSet()
        repeat(60) {
            list.turnPage(-1)
            settle(root)
            seen += root.bubbles()
        }
        assertEquals(emptyList(), (30..201).filter { "Сообщение $it" !in seen })
    }

    @Test
    fun `a sent message is scrolled to`() {
        TestChatsApp.get().inkPrefs().edit().putBoolean(InkPagedList.PREF_SCROLL, true).commit()
        logIn()
        serve(*numbered(1L..60L))
        val root = openAt(20)
        settle(root)
        repeat(4) { settle(root) }
        root.find<InkEditText>().single().setText("Привет")
        root.button("Отправить")!!.performClick()
        telegram.update(TdApi.UpdateNewMessage(Samples.text(61, Samples.ANNA, "Привет", isOutgoing = true)))
        settle(root)
        assertTrue("Привет" in root.bubbles(), root.bubbles().toString())
    }

    @Test
    fun `an edited message is edited in its notification`() {
        logIn()
        notify(listOf(notified(1, "Встреча в 5")))
        telegram.update(TdApi.UpdateNotification(3, notified(1, "Встреча в 7")))
        assertEquals(listOf("Встреча в 7"), shownTexts())
    }

    @Test
    fun `a chat marked as unread by hand is unmarked when opened`() {
        logIn(Samples.privateChat().apply { isMarkedAsUnread = true })
        serve(*numbered(1L..3L))
        openChat()
        assertEquals(false, telegram.sent<TdApi.ToggleChatIsMarkedAsUnread>().single().isMarkedAsUnread)
    }

    @Test
    fun `a link that hides its address is opened only after showing it`() {
        logIn()
        val words = "https://mybank.com"
        serve(Samples.text(1, Samples.ANNA, words).apply {
            content = TdApi.MessageText(TdApi.FormattedText(words, arrayOf(TdApi.TextEntity(0, words.length, TdApi.TextEntityTypeTextUrl("https://evil.example")))), null, null)
        })
        val activity = openChat().get()
        val root = contentRoot(activity)
        settle(root)
        assertDrawnBlackAndWhite(root)
        val bubble = root.find<BubbleView>().single()
        (bubble.text as android.text.Spanned).getSpans(0, words.length, android.text.style.ClickableSpan::class.java).single().onClick(bubble)
        assertEquals(null, shadowOf(activity).nextStartedActivity)
        root.find<InkButton>().single { it.isShown && it.text.toString() == "Открыть https://evil.example" }.performClick()
        assertEquals("https://evil.example", shadowOf(activity).nextStartedActivity.dataString)
    }

    @Test
    fun `a member made an administrator of a small group gets the field at once`() {
        val group = Samples.chat(Samples.GROUP, "Дача", TdApi.ChatTypeBasicGroup(100), 5).apply { permissions = TdApi.ChatPermissions() }
        fun status(status: TdApi.ChatMemberStatus) = telegram.update(TdApi.UpdateBasicGroup(TdApi.BasicGroup(100, 3, status, true, 0)))
        logIn(group)
        status(TdApi.ChatMemberStatusMember(0))
        serve(Samples.text(1, Samples.GROUP, "Привет"))
        val root = contentRoot(openChat(Samples.GROUP).get())
        settle(root)
        assertFalse(root.find<InkEditText>().single().isShown)
        status(TdApi.ChatMemberStatusAdministrator().apply { rights = TdApi.ChatAdministratorRights() })
        settle(root)
        assertTrue(root.find<InkEditText>().single().isShown)
    }

    @Test
    fun `a chat with very many unread messages opens on the first of them`() {
        logIn(Samples.privateChat(last = Samples.text(3000, Samples.ANNA, "Сообщение 3000"), unread = 2900).apply { lastReadInboxMessageId = 100 })
        serve(*numbered(1L..3000L))
        val root = contentRoot(openChat().get())
        settle(root)
        assertTrue("Сообщение 101" in root.bubbles(), root.bubbles().toString())
        assertTrue(telegram.sent<TdApi.ViewMessages>().flatMap { it.messageIds.toList() }.max() < 130)
    }

    @Test
    fun `an answer to a deleted message leaves the reader in place`() {
        logIn()
        val answer = Samples.text(100, Samples.ANNA, "Да").apply { replyTo = TdApi.MessageReplyToMessage().apply { chatId = Samples.ANNA; messageId = 5 } }
        serve(*numbered(10L..99L), answer, *numbered(101L..300L))
        val root = openAt(100)
        settle(root)
        val before = root.bubbles()
        root.find<InkTextView>().single { it.isShown && it.text.toString().startsWith("↩") }.performClick()
        settle(root)
        assertEquals("Этого сообщения уже нет", ShadowToast.getTextOfLatestToast())
        assertEquals(before, root.bubbles())
    }

    @Test
    fun `a redraw waiting during a jump leaves no hole`() {
        logIn()
        val answer = Samples.text(300, Samples.ANNA, "Да").apply { replyTo = TdApi.MessageReplyToMessage().apply { chatId = Samples.ANNA; messageId = 20 } }
        serve(*numbered(1L..299L), answer)
        val root = contentRoot(openChat().get())
        settle(root)
        telegram.update(TdApi.UpdateChatReadOutbox(Samples.ANNA, 300))
        root.find<InkTextView>().single { it.isShown && it.text.toString().startsWith("↩") }.performClick()
        val list = root.find<InkPagedList>().single()
        settle(root)
        val seen = root.bubbles().toMutableList()
        repeat(6) {
            list.turnPage(-1)
            settle(root)
            seen += root.bubbles()
        }
        val ids = seen.mapNotNull { it.removePrefix("Сообщение ").toIntOrNull() }.distinct().sorted()
        assertEquals((ids.first()..ids.last()).toList(), ids)
    }

    @Test
    fun `a chat follows the colors changed in another app`() {
        logIn()
        serve(*numbered(1L..3L))
        val controller = openChat()
        controller.pause()
        val old = controller.get()
        TestChatsApp.get().inkPrefs().edit().putBoolean(InkStyle.PREF_INVERTED, true).commit()
        controller.resume()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotSame(old, controller.get())
    }

    @Test
    fun `after a long break the messages between are loaded before the newest`() {
        logIn()
        serve(*numbered(1L..50L))
        val root = contentRoot(openChat().get())
        settle(root)
        serve(*numbered(1L..200L))
        val newest = Samples.text(200, Samples.ANNA, "Сообщение 200")
        telegram.update(TdApi.UpdateChatLastMessage(Samples.ANNA, null, emptyArray()))
        telegram.update(TdApi.UpdateNewMessage(newest))
        telegram.update(TdApi.UpdateChatLastMessage(Samples.ANNA, newest, emptyArray()))
        settle(root)
        val list = root.find<InkPagedList>().single()
        val seen = root.bubbles().toMutableSet()
        repeat(60) {
            list.turnPage(-1)
            settle(root)
            seen += root.bubbles()
        }
        repeat(60) {
            list.turnPage(1)
            settle(root)
            seen += root.bubbles()
        }
        assertEquals(emptyList(), (1..200).filter { "Сообщение $it" !in seen })
    }

    @Test
    fun `a message deleted while the chat was covered is gone on return`() {
        logIn()
        serve(*numbered(1L..3L))
        val controller = openChat()
        val root = contentRoot(controller.get())
        settle(root)
        controller.pause()
        telegram.hold = { query, _ -> query is TdApi.GetChatHistory }
        telegram.update(TdApi.UpdateDeleteMessages(Samples.ANNA, longArrayOf(2), true, false))
        settle(root)
        controller.resume()
        settle(root)
        assertEquals(listOf("Сообщение 1", "Сообщение 3"), root.bubbles())
    }

    private fun refuseLate(): () -> Unit {
        var refuse: (() -> Unit)? = null
        telegram.hold = { query, onResult -> (query is TdApi.SendMessage).also { if (it) refuse = { onResult(TdApi.Error(400, "PEER_FLOOD")) } } }
        return { refuse!!() }
    }

    @Test
    fun `a refused text goes before what is typed since`() {
        logIn()
        serve(*numbered(1L..3L))
        val refuse = refuseLate()
        val root = contentRoot(openChat().get())
        settle(root)
        val field = root.find<InkEditText>().single()
        field.setText("Первое")
        root.button("Отправить")!!.performClick()
        field.setText("Второе")
        refuse()
        assertEquals("Первое\nВторое", field.text.toString())
    }

    @Test
    fun `a text refused after the chat was left becomes its draft`() {
        logIn()
        serve(*numbered(1L..3L))
        val refuse = refuseLate()
        val controller = openChat()
        val root = contentRoot(controller.get())
        settle(root)
        root.find<InkEditText>().single().setText("Первое")
        root.button("Отправить")!!.performClick()
        controller.pause().stop().destroy()
        refuse()
        val draft = telegram.sent<TdApi.SetChatDraftMessage>().last().draftMessage
        assertEquals("Первое", (draft?.content as TdApi.DraftMessageContentText).text.text)
    }

    @Test
    fun `chats that did not load are asked for again`() {
        telegram.answer = { if (it is TdApi.LoadChats) TdApi.Error(500, "Request aborted") else null }
        telegram.authorize(TdApi.AuthorizationStateReady())
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        val before = telegram.sent<TdApi.LoadChats>().size
        telegram.answer = { null }
        repeat(3) { settle(root) }
        assertEquals(before + 1, telegram.sent<TdApi.LoadChats>().size)
        assertTrue("Чатов пока нет" in root.texts() || root.texts().none { it == "Загрузка…" }, root.texts().toString())
    }

    @Test
    fun `newer messages that did not load are asked for again`() {
        logIn()
        serve(*numbered(1L..50L))
        val root = contentRoot(openChat().get())
        settle(root)
        val newest = Samples.text(60, Samples.ANNA, "Сообщение 60")
        telegram.answer = { if (it is TdApi.GetChatHistory) TdApi.Error(500, "Request aborted") else null }
        telegram.update(TdApi.UpdateChatLastMessage(Samples.ANNA, newest, emptyArray()))
        serve(*numbered(1L..60L))
        repeat(4) { settle(root) }
        assertTrue("Сообщение 60" in root.bubbles(), root.bubbles().toString())
    }

    @Test
    fun `a redraw while newer messages load does not lose the end of the chat`() {
        logIn()
        serve(*numbered(1L..50L))
        val root = contentRoot(openChat().get())
        settle(root)
        val stored = numbered(1L..60L)
        serve(*stored)
        var late: (() -> Unit)? = null
        telegram.hold = { query, onResult ->
            (query is TdApi.GetChatHistory && late == null).also { if (it) late = { onResult(Samples.history(query as TdApi.GetChatHistory, stored.toList())) } }
        }
        telegram.update(TdApi.UpdateChatLastMessage(Samples.ANNA, stored.last(), emptyArray()))
        telegram.update(TdApi.UpdateMessageEdited(Samples.ANNA, 50, 1, null))
        telegram.update(TdApi.UpdateDeleteMessages(Samples.ANNA, longArrayOf(49), true, false))
        settle(root)
        late!!()
        settle(root)
        assertTrue("Сообщение 60" in root.bubbles(), root.bubbles().toString())
    }

    @Test
    fun `a failed start is explained and can be tried again`() {
        telegram.answer = { if (it is TdApi.SetTdlibParameters) TdApi.Error(400, "Can't open database") else null }
        telegram.authorize(TdApi.AuthorizationStateWaitTdlibParameters())
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        val message = root.find<InkTextView>().single { it.isShown && "Can't open database" in it.text }
        telegram.answer = { null }
        message.performClick()
        assertEquals(2, telegram.sent<TdApi.SetTdlibParameters>().size)
        assertFalse(root.texts().any { "Can't open database" in it })
    }

    private fun holdHistory(): (TdApi.Object) -> Unit {
        val asked = mutableListOf<(TdApi.Object) -> Unit>()
        telegram.hold = { query, onResult -> (query is TdApi.GetChatHistory).also { if (it) asked += onResult } }
        return { answer ->
            telegram.hold = { _, _ -> false }
            asked.single()(answer)
        }
    }

    @Test
    fun `what is typed before the history came stays`() {
        logIn()
        serve()
        val answer = holdHistory()
        val controller = openChat()
        val root = contentRoot(controller.get())
        val field = root.find<InkEditText>().single()
        assertTrue(field.isShown)
        field.setText("Привет, ты")
        answer(Samples.messages())
        settle(root)
        assertEquals("Привет, ты", field.text.toString())
    }

    @Test
    fun `what is typed in a chat that never loaded is kept as a draft`() {
        logIn()
        holdHistory()
        val controller = openChat()
        contentRoot(controller.get()).find<InkEditText>().single().setText("Привет")
        controller.pause()
        val draft = telegram.sent<TdApi.SetChatDraftMessage>().single().draftMessage
        assertEquals("Привет", (draft?.content as TdApi.DraftMessageContentText).text.text)
    }

    @Test
    fun `answers to the first message of a chat are all there on return`() {
        logIn()
        serve()
        val controller = openChat()
        val root = contentRoot(controller.get())
        settle(root)
        val pending = Samples.text(500, Samples.ANNA, "Привет", isOutgoing = true, minute = 0)
        telegram.update(TdApi.UpdateNewMessage(pending))
        settle(root)
        controller.pause()
        serve(Samples.text(1, Samples.ANNA, "Привет", isOutgoing = true), Samples.text(2, Samples.ANNA, "Да"), Samples.text(3, Samples.ANNA, "Ты где?"))
        telegram.update(TdApi.UpdateMessageSendSucceeded(Samples.text(1, Samples.ANNA, "Привет", isOutgoing = true), 500))
        telegram.update(TdApi.UpdateChatLastMessage(Samples.ANNA, Samples.text(3, Samples.ANNA, "Ты где?"), emptyArray()))
        controller.resume()
        settle(root)
        assertEquals(listOf("Привет", "Да", "Ты где?"), root.bubbles())
    }

    @Test
    fun `older messages of the same day do not move the top page`() {
        logIn()
        val stored = (1L..200L).map { Samples.text(it, Samples.ANNA, "Сообщение $it", minute = 0) }
        serve(*stored.toTypedArray())
        val root = contentRoot(openChat().get())
        val list = root.find<InkPagedList>().single()
        val late = mutableListOf<() -> Unit>()
        telegram.hold = { query, onResult -> (query is TdApi.GetChatHistory).also { if (it) late += { onResult(Samples.history(query as TdApi.GetChatHistory, stored)) } } }
        settle(root)
        repeat(30) {
            list.turnPage(1)
            settle(root)
        }
        val before = root.bubbles()
        telegram.hold = { _, _ -> false }
        late.single()()
        settle(root)
        assertTrue(before.first() in root.bubbles(), "$before ${root.bubbles()}")
    }

    @Test
    fun `a refused message does not pull the reader back to the end`() {
        logIn()
        serve(*numbered(1L..200L))
        val refuse = refuseLate()
        val root = contentRoot(openChat().get())
        settle(root)
        root.find<InkEditText>().single().setText("Первое")
        root.button("Отправить")!!.performClick()
        refuse()
        val list = root.find<InkPagedList>().single()
        repeat(3) { list.turnPage(1) }
        settle(root)
        val before = root.bubbles()
        telegram.update(TdApi.UpdateDeleteMessages(Samples.ANNA, longArrayOf(200), true, false))
        settle(root)
        assertTrue(before[1] in root.bubbles(), "$before ${root.bubbles()}")
    }

    @Test
    fun `a link typed with a capital letter opens`() {
        logIn()
        val words = "Https://example.com"
        serve(Samples.text(1, Samples.ANNA, words).apply {
            content = TdApi.MessageText(TdApi.FormattedText(words, arrayOf(TdApi.TextEntity(0, words.length, TdApi.TextEntityTypeUrl()))), null, null)
        })
        val activity = openChat().get()
        val root = contentRoot(activity)
        settle(root)
        val bubble = root.find<BubbleView>().single()
        (bubble.text as android.text.Spanned).getSpans(0, words.length, android.text.style.ClickableSpan::class.java).single().onClick(bubble)
        assertEquals("https://example.com", shadowOf(activity).nextStartedActivity.dataString)
    }
}
