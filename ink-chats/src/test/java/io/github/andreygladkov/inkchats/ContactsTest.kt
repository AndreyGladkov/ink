package io.github.andreygladkov.inkchats

import android.os.Looper
import android.view.ViewGroup
import android.view.WindowManager
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.ConversationRow
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.chats.MainActivity
import io.github.andreygladkov.inkchats.contacts.ContactsActivity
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
class ContactsTest {
    private val telegram = TestChatsApp.connected()
    private val boris = 12L

    init {
        telegram.update(TdApi.UpdateUser(Samples.user(boris, "Борис")))
        telegram.update(TdApi.UpdateUser(Samples.user(Samples.ANNA, "Анна").apply { usernames = TdApi.Usernames().apply { activeUsernames = arrayOf("anna") } }))
        telegram.authorize(TdApi.AuthorizationStateReady())
        telegram.answer = { query ->
            when (query) {
                is TdApi.SearchContacts -> if (query.query.isEmpty()) users(boris, Samples.ANNA) else if (query.query == "бор") users(boris) else users()
                is TdApi.CreatePrivateChat -> Samples.chat(query.userId, "Борис", TdApi.ChatTypePrivate(query.userId), 0).also { telegram.update(TdApi.UpdateNewChat(it)) }
                is TdApi.GetChatHistory -> Samples.messages()
                else -> null
            }
        }
    }

    private fun users(vararg ids: Long) = TdApi.Users(ids.size, ids)

    private fun open() = Robolectric.buildActivity(ContactsActivity::class.java).setup().get()

    private fun settle(root: ViewGroup, width: Int = 824, height: Int = 1648) = repeat(3) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        render(root, width, height)
    }

    private fun ViewGroup.rows() = find<ConversationRow>().map { it.title.title to it.preview.text.toString() }

    private fun ViewGroup.texts() = find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun ViewGroup.type(text: String) {
        find<InkEditText>().single().setText(text)
        settle(this)
    }

    @Test
    fun `the pencil of the chat list leads to the contacts`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = contentRoot(activity)
        settle(root)
        root.find<InkButton>().single { it.contentDescription == "Написать" }.performClick()
        assertEquals(ContactsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `the page row holds the pencil on a small screen`() {
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        settle(root, SMALL_WIDTH, SMALL_HEIGHT)
        assertTrue(root.find<InkButton>().single { it.contentDescription == "Написать" }.run { isShown && width > 0 && height > 0 })
        assertPureBlackAndWhite(drawn(root))
    }

    @Test
    fun `contacts go by name and are found by typing`() {
        val root = contentRoot(open())
        settle(root)
        assertEquals(listOf("Анна" to "@anna", "Борис" to ""), root.rows())
        assertDrawnBlackAndWhite(root)
        root.type("бор")
        assertEquals(listOf("Борис"), root.rows().map { it.first })
        root.type("яя")
        assertTrue("Ничего не найдено" in root.texts())
        root.type("")
        assertEquals(2, root.rows().size)
    }

    @Test
    fun `a contact opens the chat ready for typing`() {
        val activity = open()
        val root = contentRoot(activity)
        settle(root)
        root.find<ConversationRow>().last().performClick()
        val opened = shadowOf(activity).nextStartedActivity
        assertEquals(ChatActivity::class.java.name to boris, opened.component?.className to opened.getLongExtra("chat_id", 0))
        assertTrue(activity.isFinishing)

        val chat = Robolectric.buildActivity(ChatActivity::class.java, opened).setup().get()
        settle(contentRoot(chat))
        assertTrue(contentRoot(chat).find<InkEditText>().single().run { isShown && isFocused })
        assertEquals(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE, chat.window.attributes.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE)
    }

    @Test
    fun `a chat that cannot be opened says why`() {
        val activity = open()
        val root = contentRoot(activity)
        settle(root)
        telegram.answer = { TdApi.Error(400, "USER_INVALID") }
        root.find<ConversationRow>().first().performClick()
        assertEquals("USER_INVALID", ShadowToast.getTextOfLatestToast())
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `no contacts and a failure are told apart`() {
        telegram.answer = { if (it is TdApi.SearchContacts) users() else null }
        assertTrue("Контактов пока нет" in contentRoot(open()).texts())
        telegram.answer = { TdApi.Error(500, "Request aborted") }
        assertTrue("Request aborted" in contentRoot(open()).texts())
    }
}
