package io.github.andreygladkov.inkchats

import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.login.LoginActivity
import org.drinkless.tdlib.TdApi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(application = TestChatsApp::class, qualifiers = "ru")
class NoKeyTest {
    @Test
    fun `a build without a key says so and asks nothing`() {
        TestChatsApp.get().key = null
        val telegram = TestChatsApp.connected()
        telegram.authorize(TdApi.AuthorizationStateWaitTdlibParameters())
        assertTrue(telegram.sent<TdApi.SetTdlibParameters>().isEmpty())
        val root = contentRoot(Robolectric.buildActivity(LoginActivity::class.java).setup().get())
        assertEquals(listOf("В этой сборке нет ключа Telegram API, войти нельзя"),
            root.find<InkTextView>().filter { it.isShown && it.text.isNotEmpty() }.map { it.text.toString() })
    }
}
