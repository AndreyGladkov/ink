package io.github.andreygladkov.inkchats

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.proxy.ProxiesActivity
import io.github.andreygladkov.inkchats.proxy.ProxyEditActivity
import org.drinkless.tdlib.TdApi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestChatsApp::class, qualifiers = A9_QUALIFIERS)
class ProxyTest {
    private val telegram = TestChatsApp.connected()
    private val secret = "ee0123456789abcdef0123456789abcdef6578616d706c652e636f6d"
    private val mtproto = TdApi.Proxy("proxy.example.com", 443, TdApi.ProxyTypeMtproto(secret))
    private val socks = TdApi.Proxy("10.0.0.1", 1080, TdApi.ProxyTypeSocks5("я", "пароль"))

    private inline fun <reified T : Activity> open(intent: Intent = Intent(), width: Int = 824, height: Int = 1648): ViewGroup {
        val root = contentRoot(Robolectric.buildActivity(T::class.java, intent).setup().get())
        render(root, width, height)
        return root
    }

    private fun View.shownButtons() = find<InkButton>().filter { it.isShown }

    private fun View.named(name: String) = shownButtons().single { it.contentDescription == name }

    private fun View.field(name: String) = find<InkEditText>().single { it.contentDescription == name }

    @Test
    fun `an opened MTProto link fills the fields and is used only when saved`() {
        val link = "tg://proxy?server=proxy.example.com&port=443&secret=$secret"
        telegram.answer = { query -> (query as? TdApi.GetInternalLinkType)?.let { TdApi.InternalLinkTypeProxy(mtproto) } }
        val root = open<ProxyEditActivity>(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        assertEquals(link, telegram.sent<TdApi.GetInternalLinkType>().single().link)
        assertEquals(listOf("proxy.example.com", "443", secret), listOf("Сервер", "Порт", "Секрет").map { root.field(it).text.toString() })
        assertTrue(telegram.sent<TdApi.AddProxy>().isEmpty())

        root.named("Сохранить").performClick()
        val added = telegram.sent<TdApi.AddProxy>().single()
        assertTrue(added.enable)
        assertEquals(secret, (added.proxy.type as TdApi.ProxyTypeMtproto).secret)
    }

    @Test
    fun `a pasted link fills the fields too`() {
        telegram.answer = { query -> (query as? TdApi.GetInternalLinkType)?.let { TdApi.InternalLinkTypeProxy(socks) } }
        val root = open<ProxyEditActivity>()
        root.field("Ссылка").setText("https://t.me/socks?server=10.0.0.1&port=1080")
        render(root)
        assertEquals(listOf("10.0.0.1", "1080", "я", "пароль"), listOf("Сервер", "Порт", "Логин", "Пароль").map { root.field(it).text.toString() })
    }

    @Test
    fun `a link typed by hand is read only once it is finished`() {
        telegram.answer = { query -> (query as? TdApi.GetInternalLinkType)?.let { TdApi.InternalLinkTypeProxy(socks) } }
        val root = open<ProxyEditActivity>()
        val link = "t.me/socks?server=10.0.0.1&port=1080"
        link.forEach { root.field("Ссылка").append(it.toString()) }
        assertTrue(telegram.sent<TdApi.GetInternalLinkType>().isEmpty())
        root.named("Сохранить").performClick()
        render(root)
        assertEquals(link, telegram.sent<TdApi.GetInternalLinkType>().single().link)
        assertEquals("1080", root.field("Порт").text.toString())
        assertTrue(telegram.sent<TdApi.AddProxy>().isEmpty())
    }

    @Test
    fun `a refused proxy keeps what was typed and shows why`() {
        telegram.answer = { if (it is TdApi.AddProxy) TdApi.Error(400, "Wrong port number") else null }
        val root = open<ProxyEditActivity>()
        root.field("Сервер").setText("proxy.example.com")
        root.field("Порт").setText("443")
        root.field("Секрет").setText(secret)
        root.named("Сохранить").performClick()
        render(root)
        assertEquals("proxy.example.com", root.field("Сервер").text.toString())
        assertTrue(root.find<InkTextView>().any { "Wrong port number" in it.text })
    }

    private fun copy(text: String) = TestChatsApp.get().getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))

    private fun View.paste() {
        shownButtons().single { it.text.toString() == "Вставить скопированную ссылку" }.performClick()
        render(this)
    }

    @Test
    fun `a copied link or secret is pasted with one tap`() {
        telegram.answer = { query -> (query as? TdApi.GetInternalLinkType)?.let { TdApi.InternalLinkTypeProxy(mtproto) } }
        val root = open<ProxyEditActivity>()
        copy("просто слова")
        root.paste()
        assertTrue(root.find<InkTextView>().any { it.text.toString() == "Ссылка на прокси не скопирована" })
        copy("Прокси: tg://proxy?server=proxy.example.com&port=443&secret=$secret")
        root.paste()
        assertEquals(listOf("proxy.example.com", "443", secret), listOf("Сервер", "Порт", "Секрет").map { root.field(it).text.toString() })
        copy("dd0123456789abcdef0123456789abcdef")
        root.paste()
        assertEquals("dd0123456789abcdef0123456789abcdef", root.field("Секрет").text.toString())
    }

    @Test
    fun `a link copied before is filled in by itself, over nothing typed`() {
        telegram.answer = { query -> (query as? TdApi.GetInternalLinkType)?.let { TdApi.InternalLinkTypeProxy(mtproto) } }
        copy("https://t.me/proxy?server=proxy.example.com&port=443&secret=$secret")
        val controller = Robolectric.buildActivity(ProxyEditActivity::class.java).setup()
        val root = contentRoot(controller.get())
        controller.windowFocusChanged(true)
        render(root)
        assertEquals(secret, root.field("Секрет").text.toString())
        assertTrue(telegram.sent<TdApi.AddProxy>().isEmpty())

        root.field("Сервер").setText("other.example.com")
        controller.windowFocusChanged(false).windowFocusChanged(true)
        render(root)
        assertEquals("other.example.com", root.field("Сервер").text.toString())
    }

    @Test
    fun `saving empty fields asks to fill them`() {
        val root = open<ProxyEditActivity>()
        root.named("Сохранить").performClick()
        render(root)
        assertTrue(root.find<InkTextView>().any { it.text.toString() == "Заполните сервер и порт или вставьте ссылку" })
        assertTrue(telegram.sent<TdApi.AddProxy>().isEmpty())
    }

    @Test
    fun `half a secret is explained and not sent`() {
        val root = open<ProxyEditActivity>()
        root.field("Сервер").setText("proxy.example.com")
        root.field("Порт").setText("443")
        root.field("Секрет").setText(secret.drop(17))
        root.named("Сохранить").performClick()
        render(root)
        assertTrue(root.find<InkTextView>().any { it.text.startsWith("Секрет неполный") })
        assertTrue(telegram.sent<TdApi.AddProxy>().isEmpty())
    }

    @Test
    fun `the list shows which proxy is on, how fast each answers, and switches between them`() {
        var enabled = 1
        telegram.answer = { query ->
            when (query) {
                is TdApi.GetProxies -> TdApi.AddedProxies(arrayOf(TdApi.AddedProxy(1, 0, enabled == 1, "", mtproto), TdApi.AddedProxy(2, 0, enabled == 2, "", socks)))
                is TdApi.PingProxy -> if (query.proxy.port == 443) TdApi.Seconds(0.12) else TdApi.Error(400, "Timeout")
                is TdApi.EnableProxy -> TdApi.Ok().also { enabled = query.proxyId }
                is TdApi.DisableProxy -> TdApi.Ok().also { enabled = 0 }
                else -> null
            }
        }
        val root = open<ProxiesActivity>()
        fun row(start: String) = root.shownButtons().single { it.text.startsWith(start) }
        assertEquals("proxy.example.com:443\nMTProto, 120 мс\nНет связи через прокси", row("proxy").text.toString())
        assertEquals("10.0.0.1:1080\nSOCKS5, не отвечает", row("10.").text.toString())
        assertTrue(row("proxy").isSelected && !row("10.").isSelected)
        assertTrue(row("proxy").run { bottom <= (parent as View).height })

        telegram.update(TdApi.UpdateConnectionState(TdApi.ConnectionStateReady()))
        render(root)
        assertEquals("proxy.example.com:443\nMTProto, 120 мс\nЕсть связь через прокси", row("proxy").text.toString())

        row("10.").performClick()
        render(root)
        assertTrue(row("10.").isSelected && !row("proxy").isSelected)
        row("Без прокси").performClick()
        render(root)
        assertTrue(row("Без прокси").isSelected)
        assertFalse(row("10.").isSelected)
        assertDrawnBlackAndWhite(root)
    }

    @Test
    fun `deleting a proxy asks first`() {
        telegram.answer = { if (it is TdApi.GetProxies) TdApi.AddedProxies(arrayOf(TdApi.AddedProxy(7, 0, true, "", mtproto))) else null }
        val root = open<ProxiesActivity>()
        val question = root.menuItem("Точно удалить?", "Удалить прокси")
        assertTrue(telegram.sent<TdApi.RemoveProxy>().isEmpty())
        question.performClick()
        assertEquals(7, telegram.sent<TdApi.RemoveProxy>().single().proxyId)
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `the fields and the save button fit a small screen`() {
        val root = open<ProxyEditActivity>(width = SMALL_WIDTH, height = SMALL_HEIGHT)
        assertDrawnBlackAndWhite(root)
        assertTrue(root.named("Сохранить").isShown && root.named("Отмена").isShown)
    }

    @Test
    fun `a web proxy is refused, as nothing here could carry it`() {
        telegram.answer = { query -> (query as? TdApi.GetInternalLinkType)?.let { TdApi.InternalLinkTypeProxy(TdApi.Proxy("web.example.com", 443, TdApi.ProxyTypeWeb("a", "b"))) } }
        val root = open<ProxyEditActivity>(Intent(Intent.ACTION_VIEW, Uri.parse("tg://proxy?server=web.example.com")))
        render(root)
        assertTrue(root.find<InkTextView>().any { it.text.toString() == "Такой вид прокси не поддерживается" })
        root.named("Сохранить").performClick()
        assertTrue(telegram.sent<TdApi.AddProxy>().isEmpty())
    }

    @Test
    fun `a proxy is forgotten with the account it was set in`() {
        telegram.update(TdApi.UpdateOption("enabled_proxy_id", TdApi.OptionValueInteger(3)))
        assertTrue(TestChatsApp.get().session.hasProxy)
        telegram.authorize(TdApi.AuthorizationStateClosed())
        assertFalse(TestChatsApp.get().session.hasProxy)
    }
}
