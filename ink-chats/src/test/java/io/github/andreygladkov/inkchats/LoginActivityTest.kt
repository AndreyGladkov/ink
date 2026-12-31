package io.github.andreygladkov.inkchats

import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.chats.MainActivity
import io.github.andreygladkov.inkchats.login.LoginActivity
import org.drinkless.tdlib.TdApi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestChatsApp::class, qualifiers = A9_QUALIFIERS)
class LoginActivityTest {
    private val telegram = TestChatsApp.connected()

    private fun open(): LoginActivity = Robolectric.buildActivity(LoginActivity::class.java).setup().get()

    private val ViewGroup.field get() = find<InkEditText>().single()

    private fun View.shownTexts() = find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun ViewGroup.tap(label: String) = find<InkButton>().single { it.isShown && it.text.toString() == label }.performClick()

    private fun codeState(next: TdApi.AuthenticationCodeType? = null) =
        TdApi.AuthorizationStateWaitCode(TdApi.AuthenticationCodeInfo("79990000000", TdApi.AuthenticationCodeTypeTelegramMessage(5), next, 60))

    @Test
    fun `parameters go to TDLib with the key of the build`() {
        telegram.authorize(TdApi.AuthorizationStateWaitTdlibParameters())
        val parameters = telegram.sent<TdApi.SetTdlibParameters>().single()
        assertEquals(1 to "hash", parameters.apiId to parameters.apiHash)
        assertFalse(parameters.useTestDc)
    }

    @Test
    fun `number, code and password are asked in turn and lead to the chats`() {
        telegram.authorize(TdApi.AuthorizationStateWaitPhoneNumber())
        val activity = open()
        val root = contentRoot(activity)
        root.field.setText("+7 999 000-00-00")
        root.tap("Далее")
        assertEquals("+7 999 000-00-00", telegram.sent<TdApi.SetAuthenticationPhoneNumber>().single().phoneNumber)

        telegram.authorize(codeState())
        assertEquals("", root.field.text.toString())
        assertTrue("Код пришёл в Telegram на другом устройстве" in root.shownTexts())
        root.field.setText("12345")
        root.tap("Далее")
        assertEquals("12345", telegram.sent<TdApi.CheckAuthenticationCode>().single().code)

        telegram.authorize(TdApi.AuthorizationStateWaitPassword("кот", false, false, ""))
        assertTrue("Подсказка: кот" in root.shownTexts())
        root.field.setText(" пароль с пробелом ")
        root.tap("Далее")
        assertEquals(" пароль с пробелом ", telegram.sent<TdApi.CheckAuthenticationPassword>().single().password)

        telegram.authorize(TdApi.AuthorizationStateReady())
        assertEquals(MainActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `a wrong code is explained and can be typed again`() {
        telegram.authorize(codeState())
        telegram.answer = { TdApi.Error(400, "PHONE_CODE_INVALID") }
        val root = contentRoot(open())
        root.field.setText("1")
        root.tap("Далее")
        assertTrue("Неверный код" in root.shownTexts())
        assertTrue(root.find<InkButton>().single { it.text.toString() == "Далее" }.isEnabled)
    }

    @Test
    fun `a mistyped number can be changed at the code step`() {
        telegram.authorize(codeState(TdApi.AuthenticationCodeTypeSms(5)))
        val root = contentRoot(open())
        assertTrue("Прислать код иначе" in root.shownTexts())
        root.tap("Другой номер")
        root.field.setText("+71112223344")
        root.tap("Далее")
        assertEquals("+71112223344", telegram.sent<TdApi.SetAuthenticationPhoneNumber>().single().phoneNumber)
    }

    @Test
    fun `a code sent while another screen was open is asked for on return`() {
        telegram.authorize(codeState())
        val controller = Robolectric.buildActivity(LoginActivity::class.java).setup()
        val root = contentRoot(controller.get())
        root.tap("Другой номер")
        controller.pause()
        telegram.authorize(codeState())
        controller.resume()
        assertTrue("Код пришёл в Telegram на другом устройстве" in root.shownTexts())
    }

    @Test
    fun `the proxy can be set before logging in`() {
        telegram.authorize(TdApi.AuthorizationStateWaitPhoneNumber())
        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateConnectingToProxy()))
        val root = contentRoot(open())
        assertTrue("Прокси" in root.shownTexts() && "Подключение к прокси…" in root.shownTexts())
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `every button of the code step fits a small screen`() {
        telegram.authorize(codeState(TdApi.AuthenticationCodeTypeSms(5)))
        val root = contentRoot(open())
        assertPureBlackAndWhite(render(root, SMALL_WIDTH, SMALL_HEIGHT))
        val shown = root.find<InkButton>().filter { it.isShown }
        assertEquals(4, shown.size)
        shown.forEach { assertTrue(it.height >= it.minHeight && it.bottom <= SMALL_HEIGHT, "${it.text} ${it.top}..${it.bottom}") }
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `what the keyboard leaves no room for is reached by scrolling`() {
        telegram.authorize(TdApi.AuthorizationStateWaitPhoneNumber())
        val root = contentRoot(open())
        val scroll = root.find<ScrollView>().single()
        val proxies = root.find<InkButton>().single { it.text.toString() == "Прокси" }
        render(root, SMALL_WIDTH, SMALL_HEIGHT)
        assertFalse(scroll.canScrollVertically(1))
        render(root, SMALL_WIDTH, 300)
        assertTrue(proxies.height >= proxies.minHeight && proxies.bottom > scroll.height)
        scroll.scrollTo(0, proxies.bottom)
        assertTrue(proxies.bottom - scroll.scrollY <= scroll.height)
    }

    @Test
    fun `a number without an account can be changed`() {
        listOf(TdApi.AuthorizationStateWaitRegistration(), TdApi.AuthorizationStateWaitPassword("", false, false, "")).forEach { state ->
            telegram.authorize(state)
            val root = contentRoot(open())
            root.tap("Другой номер")
            root.field.setText("+71112223344")
            root.tap("Далее")
            assertEquals("+71112223344", telegram.sent<TdApi.SetAuthenticationPhoneNumber>().last().phoneNumber)
        }
        assertEquals(2, telegram.sent<TdApi.SetAuthenticationPhoneNumber>().size)
    }

    @Test
    fun `an error goes when a new code is asked for`() {
        telegram.authorize(codeState(TdApi.AuthenticationCodeTypeSms(5)))
        telegram.answer = { if (it is TdApi.CheckAuthenticationCode) TdApi.Error(400, "PHONE_CODE_INVALID") else null }
        val root = contentRoot(open())
        root.field.setText("1")
        root.tap("Далее")
        assertTrue("Неверный код" in root.shownTexts())
        root.tap("Прислать код иначе")
        telegram.authorize(codeState())
        assertFalse("Неверный код" in root.shownTexts())
    }

    @Test
    fun `a failed start is explained and can be tried again`() {
        telegram.answer = { if (it is TdApi.SetTdlibParameters) TdApi.Error(400, "Can't open database") else null }
        val root = contentRoot(open())
        telegram.authorize(TdApi.AuthorizationStateWaitTdlibParameters())
        assertTrue("Telegram не запустился: Can't open database" in root.shownTexts(), root.shownTexts().toString())
        telegram.answer = { null }
        root.tap("Попробовать ещё раз")
        assertEquals(2, telegram.sent<TdApi.SetTdlibParameters>().size)
        assertFalse("Попробовать ещё раз" in root.shownTexts())
    }

    @Test
    fun `leaving the account deletes the downloaded files, and closing alone does not`() {
        val downloaded = TestChatsApp.get().filesDir.resolve("td/files/documents/a.pdf").apply { parentFile!!.mkdirs(); writeText("x") }
        telegram.authorize(TdApi.AuthorizationStateClosed())
        assertTrue(downloaded.exists())
        val next = TestChatsApp.connected()
        next.authorize(TdApi.AuthorizationStateLoggingOut())
        next.authorize(TdApi.AuthorizationStateClosed())
        assertFalse(downloaded.exists())
    }

    @Test
    fun `a code in words can be typed`() {
        telegram.authorize(TdApi.AuthorizationStateWaitCode(TdApi.AuthenticationCodeInfo("79990000000", TdApi.AuthenticationCodeTypeSmsWord("a"), null, 60)))
        assertEquals(InputType.TYPE_CLASS_TEXT, contentRoot(open()).field.inputType)
        telegram.authorize(codeState())
        assertEquals(InputType.TYPE_CLASS_NUMBER, contentRoot(open()).field.inputType)
    }
}
