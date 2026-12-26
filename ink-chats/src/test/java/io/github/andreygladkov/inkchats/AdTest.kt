package io.github.andreygladkov.inkchats

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.BubbleView
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.chat.AdView
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.media.PhotoActivity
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
class AdTest {
    private val telegram = TestChatsApp.connected()
    private var posts = (1L..3L).map { Samples.text(it, Samples.CHANNEL, "Пост $it") }
    private var answers: (TdApi.Function<*>) -> TdApi.Object? = { null }
    private var ads: List<TdApi.SponsoredMessage> = listOf(ad())

    private fun ad(content: TdApi.MessageContent = TdApi.MessageText(TdApi.FormattedText("Лучшие семена для дачи", emptyArray()), null, null), about: String = "ООО Семена", url: String = "https://t.me/semena") =
        TdApi.SponsoredMessage(900, false, true, content, TdApi.AdvertisementSponsor(url, null, about), "Семена", "Открыть канал", 0, 0, "")

    private fun open(chat: Long = Samples.CHANNEL, width: Int = 824, height: Int = 1648): ChatActivity {
        telegram.update(TdApi.UpdateUser(Samples.user(Samples.ANNA, "Анна")))
        telegram.update(TdApi.UpdateNewChat(Samples.privateChat()))
        telegram.update(TdApi.UpdateSupergroup(TdApi.Supergroup().apply { id = 200; status = TdApi.ChatMemberStatusMember(0) }))
        telegram.update(TdApi.UpdateNewChat(Samples.chat(Samples.CHANNEL, "Дача", TdApi.ChatTypeSupergroup(200, true), 5)))
        telegram.authorize(TdApi.AuthorizationStateReady())
        telegram.answer = { query ->
            answers(query) ?: when (query) {
                is TdApi.GetChatHistory -> Samples.history(query, posts)
                is TdApi.GetChatSponsoredMessages -> TdApi.SponsoredMessages(ads.toTypedArray(), 0)
                is TdApi.DownloadFile -> Samples.file(query.fileId, isLoading = true)
                else -> null
            }
        }
        val activity = Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(TestChatsApp.get(), chat)).setup().get()
        settle(contentRoot(activity), width, height)
        return activity
    }

    private fun settle(root: ViewGroup, width: Int = 824, height: Int = 1648) = repeat(3) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        render(root, width, height)
        root.viewTreeObserver.dispatchOnPreDraw()
    }

    private fun View.texts() = find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun View.ad() = find<AdView>().singleOrNull()

    private fun View.tap(label: String) = find<InkButton>().single { it.isShown && it.text.toString() == label }.performClick()

    private fun View.act(label: String) = ad()!!.find<InkActionMenu>().single().actions.single { it.label == label }.onClick()

    @Test
    fun `an advertisement stands below the posts, is named one, and is reported as read once`() {
        val root = contentRoot(open())
        assertTrue(root.texts().containsAll(listOf("Пост 3", "Реклама", "Семена", "Лучшие семена для дачи", "Открыть канал")), root.texts().toString())
        assertTrue(root.texts().indexOf("Пост 3") < root.texts().indexOf("Реклама"))
        assertDrawnBlackAndWhite(root)
        settle(root)
        val views = telegram.sent<TdApi.ViewMessages>().filter { 900L in it.messageIds }
        assertEquals(1, views.size)
        assertFalse(telegram.sent<TdApi.ViewMessages>().any { 900L in it.messageIds && it.messageIds.size > 1 })
    }

    @Test
    fun `only channels have advertisements`() {
        posts = listOf(Samples.text(1, Samples.ANNA, "Привет"))
        val root = contentRoot(open(Samples.ANNA))
        assertTrue(telegram.sent<TdApi.GetChatSponsoredMessages>().isEmpty())
        assertEquals(null, root.ad())
    }

    @Test
    fun `an advertisement not turned to is not reported as read`() {
        posts = (1L..80L).map { Samples.text(it, Samples.CHANNEL, "Пост $it") }
        val activity = open()
        val root = contentRoot(activity)
        root.find<InkPagedList>().single().turnPage(1)
        telegram.sent.clear()
        ads = listOf(ad().apply { messageId = 901 })
        settle(root)
        assertEquals(null, root.ad())
        assertTrue(telegram.sent<TdApi.ViewMessages>().none { 901L in it.messageIds })
    }

    @Test
    fun `a scrolled channel keeps its unread posts apart from the advertisement`() {
        TestChatsApp.get().inkPrefs().edit().putBoolean(InkPagedList.PREF_SCROLL, true).commit()
        val root = contentRoot(open())
        assertTrue("Реклама" in root.texts())
        assertTrue(telegram.sent<TdApi.ViewMessages>().filter { 900L in it.messageIds }.all { it.messageIds.size == 1 })
    }

    @Test
    fun `the button is reported and leads to the channel inside the app`() {
        answers = {
            when (it) {
                is TdApi.GetInternalLinkType -> TdApi.InternalLinkTypePublicChat("semena", "", false, "")
                is TdApi.SearchPublicChat -> Samples.privateChat()
                else -> null
            }
        }
        val activity = open()
        contentRoot(activity).tap("Открыть канал")
        assertEquals(900L to false, telegram.sent<TdApi.ClickChatSponsoredMessage>().single().let { it.messageId to it.isMediaClick })
        assertEquals("semena", telegram.sent<TdApi.SearchPublicChat>().single().username)
        assertEquals(Samples.ANNA, shadowOf(activity).nextStartedActivity.getLongExtra("chat_id", 0))
    }

    @Test
    fun `an address outside Telegram is shown before it is opened`() {
        answers = { if (it is TdApi.GetInternalLinkType) TdApi.Error(404, "Not Found") else null }
        ads = listOf(ad(url = "https://semena.example"))
        val activity = open()
        val root = contentRoot(activity)
        root.tap("Открыть канал")
        assertEquals(null, shadowOf(activity).nextStartedActivity)
        root.tap("Открыть https://semena.example")
        assertEquals("https://semena.example", shadowOf(activity).nextStartedActivity.dataString)
    }

    @Test
    fun `the sponsor is told about on request`() {
        val root = contentRoot(open())
        root.act("О рекламодателе")
        settle(root)
        assertTrue("ООО Семена" in root.texts())
        root.tap("Закрыть")
        settle(root)
        assertTrue("Лучшие семена для дачи" in root.texts())
    }

    @Test
    fun `a report asks for the reason and takes the advertisement away`() {
        answers = {
            when {
                it !is TdApi.ReportChatSponsoredMessage -> null
                it.optionId.isEmpty() -> TdApi.ReportSponsoredResultOptionRequired("Что не так?", arrayOf(TdApi.ReportOption(byteArrayOf(7), "Обман")))
                else -> TdApi.ReportSponsoredResultOk()
            }
        }
        val root = contentRoot(open())
        root.act("Пожаловаться")
        settle(root)
        assertTrue("Что не так?" in root.texts())
        assertDrawnBlackAndWhite(root)
        root.tap("Обман")
        settle(root)
        assertEquals(listOf(7), telegram.sent<TdApi.ReportChatSponsoredMessage>().last().optionId.map { it.toInt() })
        assertEquals("Жалоба отправлена", ShadowToast.getTextOfLatestToast())
        assertEquals(null, root.ad())
    }

    private fun photo(file: TdApi.File) = Samples.photo(1, Samples.CHANNEL, TdApi.FormattedText("Семена на фото", emptyArray()), file, file).content

    @Test
    fun `a picture is waited for, opens the link by a tap, and is enlarged by its own button`() {
        val file = Samples.file(5).apply { remote = TdApi.RemoteFile().apply { id = "far" } }
        ads = listOf(ad(photo(file)))
        val activity = open()
        val root = contentRoot(activity)
        assertEquals(null, root.ad())
        telegram.update(TdApi.UpdateFile(Samples.file(5, "/photo.jpg").apply { remote = file.remote }))
        settle(root)
        assertTrue("Семена на фото" in root.texts())
        root.act("На весь экран")
        val enlarged = shadowOf(activity).nextStartedActivity
        assertEquals(PhotoActivity::class.java.name to "far", enlarged.component?.className to enlarged.getStringExtra("remote_file"))
        assertTrue(telegram.sent<TdApi.ClickChatSponsoredMessage>().isEmpty())
        Robolectric.buildActivity(PhotoActivity::class.java, enlarged).setup()
        assertEquals("far", telegram.sent<TdApi.GetRemoteFile>().single().remoteFileId)
        root.find<View>().single { it.contentDescription == "Фото" }.performClick()
        assertTrue(telegram.sent<TdApi.ClickChatSponsoredMessage>().single().isMediaClick)
    }

    @Test
    fun `without its picture the words are still shown`() {
        answers = { if (it is TdApi.DownloadFile) TdApi.Error(400, "no") else null }
        ads = listOf(ad(photo(Samples.file(5))))
        assertTrue("Семена на фото" in contentRoot(open()).texts())
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `on a small screen a channel opens on its last post`() {
        val long = "Семена ".repeat(22).trim()
        posts = (1L..30L).map { Samples.text(it, Samples.CHANNEL, "Пост $it") }
        ads = listOf(ad(TdApi.MessageText(TdApi.FormattedText(long, emptyArray()), null, null)))
        val root = contentRoot(open(width = SMALL_WIDTH, height = SMALL_HEIGHT))
        assertTrue("Пост 30" in root.find<BubbleView>().map { it.text.toString() }, root.texts().toString())
    }
}
