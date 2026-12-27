package io.github.andreygladkov.inkchats

import android.content.ClipboardManager
import android.os.Looper
import android.text.Spanned
import android.text.style.ClickableSpan
import android.view.ViewGroup
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.BubbleView
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.proxy.ProxyEditActivity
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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestChatsApp::class, qualifiers = A9_QUALIFIERS)
class MessageButtonsTest {
    private val telegram = TestChatsApp.connected()
    private val proxyLink = "https://t.me/proxy?server=a.com&port=443&secret=00112233445566778899aabbccddeeff"
    private lateinit var activity: ChatActivity
    private lateinit var root: ViewGroup

    private fun button(text: String, type: TdApi.InlineKeyboardButtonType) = TdApi.InlineKeyboardButton(text, 0, TdApi.ButtonStyleDefault(), type)

    private fun keyboard(vararg rows: Array<TdApi.InlineKeyboardButton>) = TdApi.ReplyMarkupInlineKeyboard(arrayOf(*rows), false)

    private fun open(message: TdApi.Message, answer: (TdApi.Function<*>) -> TdApi.Object? = { null }) {
        telegram.update(TdApi.UpdateUser(Samples.user(Samples.ANNA, "Анна")))
        telegram.update(TdApi.UpdateNewChat(Samples.privateChat()))
        telegram.authorize(TdApi.AuthorizationStateReady())
        telegram.answer = { query ->
            when (query) {
                is TdApi.GetChatHistory -> Samples.history(query, listOf(message))
                is TdApi.GetChat -> TestChatsApp.get().session.chats.chat(query.chatId)
                is TdApi.GetInternalLinkType -> TdApi.InternalLinkTypeProxy().takeIf { query.link == proxyLink }
                else -> null
            } ?: answer(query)
        }
        activity = Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(TestChatsApp.get(), Samples.ANNA)).setup().get()
        root = contentRoot(activity)
        settle()
    }

    private fun settle() = repeat(3) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        render(root, 824, 1648)
    }

    private fun tap(text: String) = root.find<InkButton>().single { it.isShown && it.text.toString() == text }.performClick()

    private fun openedProxy() = shadowOf(activity).nextStartedActivity.let { it.component?.className to it.dataString }

    @Test
    fun `a connect button opens its proxy in this app`() {
        open(Samples.text(1, Samples.ANNA, "MTProto").apply { replyMarkup = keyboard(arrayOf(button("Connect", TdApi.InlineKeyboardButtonTypeUrl(proxyLink)))) })
        assertDrawnBlackAndWhite(root)
        tap("Connect")
        assertEquals(ProxyEditActivity::class.java.name to proxyLink, openedProxy())
    }

    @Test
    fun `a proxy link in the text opens in this app too`() {
        open(Samples.text(1, Samples.ANNA, proxyLink).apply {
            content = TdApi.MessageText(TdApi.FormattedText(proxyLink, arrayOf(TdApi.TextEntity(0, proxyLink.length, TdApi.TextEntityTypeUrl()))), null, null)
        })
        val bubble = root.find<BubbleView>().single()
        (bubble.text as Spanned).getSpans(0, proxyLink.length, ClickableSpan::class.java).single().onClick(bubble)
        assertEquals(ProxyEditActivity::class.java.name to proxyLink, openedProxy())
    }

    @Test
    fun `a button out of Telegram shows its address first`() {
        open(Samples.text(1, Samples.ANNA, "Сайт").apply { replyMarkup = keyboard(arrayOf(button("Подробнее", TdApi.InlineKeyboardButtonTypeUrl("https://example.com/")))) })
        tap("Подробнее")
        assertNull(shadowOf(activity).nextStartedActivity)
        tap("Открыть https://example.com/")
        assertEquals("https://example.com/", shadowOf(activity).nextStartedActivity.dataString)
    }

    @Test
    fun `a button of a bot sends its data and says the answer`() {
        val message = Samples.text(1, Samples.ANNA, "Да или нет?").apply {
            replyMarkup = keyboard(
                arrayOf(button("Да", TdApi.InlineKeyboardButtonTypeCallback(byteArrayOf(1, 2))), button("Нет", TdApi.InlineKeyboardButtonTypeCallback(byteArrayOf(3)))),
                arrayOf(button("Код", TdApi.InlineKeyboardButtonTypeCopyText("1234")), button("Играть", TdApi.InlineKeyboardButtonTypeCallbackGame())),
            )
        }
        open(message) { if (it is TdApi.GetCallbackQueryAnswer) TdApi.CallbackQueryAnswer("Принято", false, "") else null }
        assertDrawnBlackAndWhite(root)
        tap("Да")
        val asked = telegram.sent<TdApi.GetCallbackQueryAnswer>().single()
        assertEquals(1L, asked.messageId)
        assertContentEquals(byteArrayOf(1, 2), (asked.payload as TdApi.CallbackQueryPayloadData).data)
        assertEquals("Принято", ShadowToast.getTextOfLatestToast())
        tap("Код")
        assertEquals("1234", activity.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text.toString())
        tap("Играть")
        assertEquals("Здесь эта кнопка не работает", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `an edited message gets its new buttons, and holding one selects the message`() {
        open(Samples.text(1, Samples.ANNA, "Меню").apply { replyMarkup = keyboard(arrayOf(button("Старая", TdApi.InlineKeyboardButtonTypeCallback(byteArrayOf())))) })
        telegram.update(TdApi.UpdateMessageEdited(Samples.ANNA, 1, 1, keyboard(arrayOf(button("Новая", TdApi.InlineKeyboardButtonTypeCallback(byteArrayOf()))))))
        settle()
        val shown = root.find<InkButton>().filter { it.isShown }
        assertTrue(shown.none { it.text.toString() == "Старая" })
        shown.single { it.text.toString() == "Новая" }.performLongClick()
        assertTrue(root.find<BubbleView>().single().isHighlighted)
    }
}
