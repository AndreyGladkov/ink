package io.github.andreygladkov.inkchats

import android.graphics.Insets
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.inkchats.chat.BotKeyboardView
import io.github.andreygladkov.inkchats.chat.ChatActivity
import org.drinkless.tdlib.TdApi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestChatsApp::class, qualifiers = A9_QUALIFIERS)
class BotKeyboardTest {
    private val telegram = TestChatsApp.connected()
    private val bot = 13L
    private val me = 1L
    private lateinit var root: ViewGroup

    private fun key(text: String, type: TdApi.KeyboardButtonType = TdApi.KeyboardButtonTypeText()) = TdApi.KeyboardButton(text, 0, TdApi.ButtonStyleDefault(), type)

    private fun offer(id: Long, vararg rows: List<TdApi.KeyboardButton>, isOneTime: Boolean = false, chatId: Long = bot, isUsed: Boolean = false) = Samples.text(id, chatId, "Выберите действие", from = bot).apply {
        replyMarkup = TdApi.ReplyMarkupShowKeyboard().apply {
            this.rows = rows.map { it.toTypedArray() }.toTypedArray()
            oneTime = isOneTime
            isPersonal = !isUsed
            inputFieldPlaceholder = "Что делаем?"
        }
    }

    private val menu = offer(5, listOf(key("Мои заказы"), key("Адреса")), listOf(key("Поддержка")))

    private fun open(vararg stored: TdApi.Message, chat: TdApi.Chat = Samples.chat(bot, "Доставка", TdApi.ChatTypePrivate(bot), 5), keyboard: Long = stored.lastOrNull()?.id ?: 0, width: Int = 824, height: Int = 1648) {
        telegram.update(TdApi.UpdateOption("my_id", TdApi.OptionValueInteger(me)))
        telegram.update(TdApi.UpdateUser(Samples.user(me, "Я").apply { phoneNumber = "79990000000" }))
        telegram.update(TdApi.UpdateUser(Samples.user(bot, "Доставка").apply { type = TdApi.UserTypeBot() }))
        telegram.update(TdApi.UpdateNewChat(chat.apply { replyMarkupMessageId = keyboard; lastMessage = stored.lastOrNull() }))
        telegram.authorize(TdApi.AuthorizationStateReady())
        telegram.answer = { query ->
            when (query) {
                is TdApi.GetChatHistory -> Samples.history(query, stored.toList())
                is TdApi.GetMessage -> stored.find { it.id == query.messageId }
                else -> null
            }
        }
        root = contentRoot(Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(TestChatsApp.get(), chat.id)).setup().get())
        settle(width, height)
    }

    private fun settle(width: Int = 824, height: Int = 1648) = repeat(3) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        render(root, width, height)
    }

    private fun buttons() = root.find<InkButton>().filter { it.isShown }

    private fun labels() = root.find<BotKeyboardView>().single().find<InkButton>().filter { it.isShown && !it.text.isNullOrEmpty() }.map { it.text.toString() }

    private fun tap(text: String) = buttons().single { it.text.toString() == text }.performClick()

    private fun press(name: String) = buttons().single { it.contentDescription == name }.performClick()

    private fun type(isOpen: Boolean) {
        root.dispatchApplyWindowInsets(WindowInsets.Builder().setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, if (isOpen) 700 else 0)).setVisible(WindowInsets.Type.ime(), isOpen).build())
        settle()
    }

    @Test
    fun `a button of the keyboard is sent as a message and leaves what is typed`() {
        open(menu)
        assertEquals(listOf("Мои заказы", "Адреса", "Поддержка"), labels())
        assertDrawnBlackAndWhite(root)
        val field = root.find<InkEditText>().single()
        assertEquals("Что делаем?", field.hint.toString())
        field.setText("Черновик")
        tap("Адреса")
        val sent = telegram.sent<TdApi.SendMessage>().single()
        assertEquals("Адреса", (sent.inputMessageContent as TdApi.InputMessageText).text.text)
        assertEquals(null, sent.replyTo)
        assertEquals("Черновик", field.text.toString())
        assertTrue(telegram.sent<TdApi.DeleteChatReplyMarkup>().isEmpty())
    }

    @Test
    fun `the keyboard makes room for the letters and comes back after them`() {
        open(menu)
        type(isOpen = true)
        assertTrue(labels().isEmpty())
        type(isOpen = false)
        assertEquals(3, labels().size)
        press("Кнопки бота")
        assertTrue(labels().isEmpty())
        press("Кнопки бота")
        assertEquals(3, labels().size)
    }

    @Test
    fun `a new keyboard replaces the old one and an empty one takes it away`() {
        open(menu)
        press("Кнопки бота")
        telegram.update(TdApi.UpdateChatReplyMarkup(bot, offer(6, listOf(key("Назад")))))
        settle()
        assertEquals(listOf("Назад"), labels())
        telegram.update(TdApi.UpdateChatReplyMarkup(bot, null))
        settle()
        assertTrue(labels().isEmpty())
        assertTrue(buttons().none { it.contentDescription == "Кнопки бота" })
    }

    @Test
    fun `a keyboard for one use is given back only once the answer is accepted`() {
        open(offer(5, listOf(key("Да"), key("Нет")), isOneTime = true))
        val before = telegram.answer
        telegram.answer = { if (it is TdApi.SendMessage) TdApi.Error(400, "PEER_FLOOD") else before(it) }
        tap("Да")
        assertEquals("PEER_FLOOD", ShadowToast.getTextOfLatestToast())
        assertTrue(telegram.sent<TdApi.DeleteChatReplyMarkup>().isEmpty())
        telegram.answer = before
        tap("Да")
        assertEquals(5L, telegram.sent<TdApi.DeleteChatReplyMarkup>().single().messageId)
    }

    /** TDLib keeps a keyboard for one use after it is given back, only no longer to be shown by itself. */
    private fun giveBackAsTdlibDoes(used: TdApi.Message) {
        val before = telegram.answer
        telegram.answer = { query ->
            if (query is TdApi.DeleteChatReplyMarkup) telegram.update(TdApi.UpdateChatReplyMarkup(bot, used))
            before(query)
        }
    }

    @Test
    fun `a keyboard for one use closes after each answer and can be opened again`() {
        val rows = listOf(key("Да"), key("Нет"))
        open(offer(5, rows, isOneTime = true))
        giveBackAsTdlibDoes(offer(5, rows, isOneTime = true, isUsed = true))
        tap("Да")
        settle()
        assertTrue(labels().isEmpty())
        repeat(2) {
            press("Кнопки бота")
            assertEquals(listOf("Да", "Нет"), labels())
            tap("Нет")
            settle()
            assertTrue(labels().isEmpty())
        }
    }

    @Test
    fun `a used keyboard stays closed when the chat is opened`() {
        open(offer(5, listOf(key("Да")), isOneTime = true, isUsed = true))
        assertTrue(labels().isEmpty())
        press("Кнопки бота")
        assertEquals(listOf("Да"), labels())
    }

    @Test
    fun `a second tap made before the panel shows the first sends nothing`() {
        open(menu)
        repeat(2) { tap("Адреса") }
        assertEquals(1, telegram.sent<TdApi.SendMessage>().size)
        tap("Поддержка")
        assertEquals(2, telegram.sent<TdApi.SendMessage>().size)
        settle()
        tap("Поддержка")
        assertEquals(3, telegram.sent<TdApi.SendMessage>().size)
    }

    @Test
    fun `the question about the phone number goes away with the keyboard that asked it`() {
        val asking = "Отправить боту мой номер +79990000000"
        val request = key("Мой номер", TdApi.KeyboardButtonTypeRequestPhoneNumber())
        listOf(null, offer(6, listOf(key("Да")), isOneTime = true)).forEach { next ->
            open(offer(5, listOf(request)))
            tap("Мой номер")
            assertEquals(1, buttons().count { it.text.toString() == asking })
            telegram.update(TdApi.UpdateChatReplyMarkup(bot, next))
            settle()
            assertEquals(0, buttons().count { it.text.toString() == asking })
        }
    }

    @Test
    fun `a start is not offered until the chat is known to be empty`() {
        var loaded: ((TdApi.Object) -> Unit)? = null
        telegram.hold = { query, onResult -> (query is TdApi.GetChatHistory).also { if (it) loaded = onResult } }
        open()
        assertTrue(buttons().none { it.text.toString() == "Старт" })
        telegram.hold = { _, _ -> false }
        loaded!!(TdApi.Error(500, "Нет сети"))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(buttons().none { it.text.toString() == "Старт" })
        settle()
        settle()
        assertEquals(1, buttons().count { it.text.toString() == "Старт" })
    }

    @Test
    fun `the phone number is sent only when asked twice, and other requests are refused`() {
        open(offer(5, listOf(key("Мой номер", TdApi.KeyboardButtonTypeRequestPhoneNumber()), key("Где я", TdApi.KeyboardButtonTypeRequestLocation()))))
        tap("Где я")
        assertEquals("Здесь эта кнопка не работает", ShadowToast.getTextOfLatestToast())
        tap("Мой номер")
        assertTrue(telegram.sent<TdApi.SendMessage>().isEmpty())
        tap("Отправить боту мой номер +79990000000")
        val contact = (telegram.sent<TdApi.SendMessage>().single().inputMessageContent as TdApi.InputMessageContact).contact
        assertEquals("79990000000" to me, contact.phoneNumber to contact.userId)
    }

    @Test
    fun `in a group the answer goes to the message with the keyboard`() {
        telegram.update(TdApi.UpdateBasicGroup(TdApi.BasicGroup().apply { id = 100; status = TdApi.ChatMemberStatusMember(0) }))
        open(offer(5, listOf(key("Да")), chatId = Samples.GROUP), chat = Samples.chat(Samples.GROUP, "Дача", TdApi.ChatTypeBasicGroup(100), 5))
        tap("Да")
        assertEquals(5L, (telegram.sent<TdApi.SendMessage>().single().replyTo as TdApi.InputMessageReplyToMessage).messageId)
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `a long keyboard is turned by three rows and leaves room for the chat`() {
        open(offer(5, *(1..7).map { listOf(key("Кнопка $it")) }.toTypedArray()), width = SMALL_WIDTH, height = SMALL_HEIGHT)
        fun turned(name: String): List<String> {
            press(name)
            settle(SMALL_WIDTH, SMALL_HEIGHT)
            return labels()
        }
        assertEquals(listOf("Кнопка 1", "Кнопка 2", "Кнопка 3"), labels())
        assertTrue(buttons().none { it.contentDescription == "Предыдущие кнопки" })
        assertEquals(listOf("Кнопка 4", "Кнопка 5", "Кнопка 6"), turned("Ещё кнопки"))
        assertEquals(listOf("Кнопка 5", "Кнопка 6", "Кнопка 7"), turned("Ещё кнопки"))
        assertTrue(buttons().none { it.contentDescription == "Ещё кнопки" })
        assertEquals(listOf("Кнопка 2", "Кнопка 3", "Кнопка 4"), turned("Предыдущие кнопки"))
        assertTrue(root.find<BotKeyboardView>().single().boundsIn(root).height() < root.height / 2)
    }

    private fun View.boundsIn(root: ViewGroup) = Rect(0, 0, width, height).also { root.offsetDescendantRectToMyCoords(this, it) }

    @Test
    fun `an empty chat with a bot offers to start it`() {
        open()
        assertFalse(root.find<InkEditText>().single().isShown)
        tap("Старт")
        assertFalse(buttons().single { it.text.toString() == "Старт" }.isEnabled)
        val started = telegram.sent<TdApi.SendBotStartMessage>().single()
        assertEquals(bot to bot, started.botUserId to started.chatId)
        telegram.update(TdApi.UpdateNewMessage(Samples.text(1, bot, "/start", isOutgoing = true)))
        settle()
        assertTrue(buttons().none { it.text.toString() == "Старт" })
        assertTrue(root.find<InkEditText>().single().isShown)
    }

    @Test
    fun `an empty chat with a person offers no start`() {
        open(chat = Samples.privateChat())
        assertTrue(buttons().none { it.text.toString() == "Старт" })
    }
}
