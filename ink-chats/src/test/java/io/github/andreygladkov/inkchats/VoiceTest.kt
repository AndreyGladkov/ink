package io.github.andreygladkov.inkchats

import android.Manifest
import android.media.AudioManager
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.letQuestionBeRead
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.chat.VoiceBar
import io.github.andreygladkov.inkchats.media.Recording
import io.github.andreygladkov.inkchats.media.UnsentVoices
import io.github.andreygladkov.inkchats.media.VoiceRecorder
import io.github.andreygladkov.inkchats.media.VoiceRow
import io.github.andreygladkov.inkchats.media.Waveform
import io.github.andreygladkov.inkchats.tabs.Favorites
import org.drinkless.tdlib.TdApi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.nio.file.Files
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestChatsApp::class, qualifiers = A9_QUALIFIERS)
class VoiceTest {
    private val telegram = TestChatsApp.connected()

    private fun open(vararg stored: TdApi.Message): ActivityController<ChatActivity> {
        listOf("/voice/a.ogg", "/voice/b.ogg").forEach { ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(it), ShadowMediaPlayer.MediaInfo(34_000, 0)) }
        telegram.update(TdApi.UpdateUser(Samples.user(Samples.ANNA, "Анна")))
        telegram.update(TdApi.UpdateNewChat(Samples.privateChat()))
        telegram.authorize(TdApi.AuthorizationStateReady())
        telegram.answer = { query ->
            when (query) {
                is TdApi.GetChatHistory -> Samples.history(query, stored.toList())
                is TdApi.DownloadFile -> Samples.file(query.fileId, isLoading = true)
                else -> null
            }
        }
        return Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(app, Samples.ANNA)).setup().also { settle(contentRoot(it.get())) }
    }

    private val app = TestChatsApp.get()

    private fun settle(root: ViewGroup) = repeat(2) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        render(root)
    }

    private fun ViewGroup.voices() = find<VoiceRow>().map { it.find<InkButton>().first() }

    private fun View.button(name: String) = find<InkButton>().single { it.isShown && it.contentDescription == name }

    private fun View.texts() = find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    @Test
    fun `a voice message is downloaded and then plays by itself`() {
        val root = contentRoot(open(Samples.voice(1, Samples.ANNA, Samples.file(5))).get())
        assertEquals("0:34, скачать и слушать", root.voices().single().text.toString())
        root.voices().single().performClick()
        settle(root)
        telegram.update(TdApi.UpdateFile(Samples.file(5, "/voice/a.ogg")))
        settle(root)
        assertEquals("0:34, играет", root.voices().single().text.toString())
        assertEquals(1L, telegram.sent<TdApi.OpenMessageContent>().single().messageId)
        assertDrawnBlackAndWhite(root)
        root.voices().single().performClick()
        assertEquals("0:34, пауза", root.voices().single().text.toString())
    }

    @Test
    fun `another voice message stops the first, and the speed is kept`() {
        val controller = open(Samples.voice(1, Samples.ANNA, Samples.file(5, "/voice/a.ogg")), Samples.voice(2, Samples.ANNA, Samples.file(6, "/voice/b.ogg")))
        val root = contentRoot(controller.get())
        val (first, second) = root.voices()
        first.performClick()
        root.button("Скорость").performClick()
        assertEquals("1.5×", root.button("Скорость").text.toString())
        second.performClick()
        assertEquals(listOf("0:34, слушать", "0:34, играет"), listOf(first, second).map { it.text.toString() })
        assertEquals("1.5×", root.button("Скорость").text.toString())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(40))
        assertEquals("0:34, слушать", root.voices().last().text.toString())
        controller.pause().stop().destroy()
    }

    @Test
    fun `a recording is sent as a voice message`() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val root = contentRoot(open(Samples.text(1, Samples.ANNA, "Привет")).get())
        root.button("Записать голосовое").performClick()
        assertTrue("Идёт запись…" in root.texts())
        assertFalse(root.find<InkEditText>().single().isShown)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        root.button("Отправить").performClick()
        val voice = (telegram.sent<TdApi.SendMessage>().single().inputMessageContent as TdApi.InputMessageVoiceNote).voiceNote
        assertEquals(3, voice.duration)
        assertTrue((voice.voiceNote as TdApi.InputFileLocal).path.endsWith(".ogg"))
        assertTrue(root.find<InkEditText>().single().isShown)
    }

    @Test
    fun `leaving the chat keeps a recording until it is sent or deleted`() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val controller = open(Samples.text(1, Samples.ANNA, "Привет"))
        val root = contentRoot(controller.get())
        root.button("Записать голосовое").performClick()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        controller.pause()
        controller.resume()
        settle(root)
        assertTrue("Записано, 0:05" in root.texts(), root.texts().toString())
        root.button("Удалить запись").performClick()
        assertTrue(root.find<InkEditText>().single().isShown)
        assertTrue(telegram.sent<TdApi.SendMessage>().isEmpty())
    }

    @Test
    fun `the button records only while nothing is typed`() {
        val root = contentRoot(open(Samples.text(1, Samples.ANNA, "Привет")).get())
        root.button("Записать голосовое")
        root.find<InkEditText>().single().setText("Да")
        assertTrue(root.find<InkButton>().none { it.isShown && it.contentDescription == "Записать голосовое" })
        root.button("Отправить")
    }

    @Test
    fun `loudness is packed by five bits from the lowest`() {
        assertEquals(listOf(0b11111, 0b01111100).map { it.toByte() }, Waveform.encode(listOf(100, 0, 100)).toList())
        assertEquals(63, Waveform.encode(List(1000) { it }).size)
    }

    @Test
    fun `a paused message gives the sound back to other apps`() {
        val root = contentRoot(open(Samples.voice(1, Samples.ANNA, Samples.file(5, "/voice/a.ogg"))).get())
        val audio = shadowOf(app.getSystemService(AudioManager::class.java))
        root.voices().single().performClick()
        assertEquals(null, audio.lastAbandonedAudioFocusRequest)
        root.voices().single().performClick()
        assertTrue(audio.lastAbandonedAudioFocusRequest != null)
    }

    @Test
    fun `nothing plays into a recording`() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val root = contentRoot(open(Samples.voice(1, Samples.ANNA, Samples.file(5))).get())
        root.voices().single().performClick()
        root.button("Записать голосовое").performClick()
        telegram.update(TdApi.UpdateFile(Samples.file(5, "/voice/a.ogg")))
        settle(root)
        root.voices().single().performClick()
        assertEquals("0:34, слушать", root.voices().single().text.toString())
    }

    private fun recordings() = VoiceRecorder.folder(app).listFiles().orEmpty().toList()

    @Test
    fun `a deleted recording leaves no file, and leaving the account deletes the sent ones`() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val root = contentRoot(open(Samples.text(1, Samples.ANNA, "Привет")).get())
        root.button("Записать голосовое").performClick()
        VoiceRecorder.folder(app).resolve("1.ogg").writeText("sent before")
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        root.button("Удалить запись").performClick()
        assertEquals(listOf("1.ogg"), recordings().map { it.name })
        Favorites.set(app, setOf(Samples.ANNA))
        telegram.authorize(TdApi.AuthorizationStateLoggingOut())
        assertTrue(recordings().isEmpty())
        assertTrue(Favorites.get(app).isEmpty())
    }

    private fun record(root: ViewGroup, seconds: Long = 5) {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        root.button("Записать голосовое").performClick()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
    }

    @Test
    fun `an unsent recording is there when the chat is opened again`() {
        val controller = open(Samples.text(1, Samples.ANNA, "Привет"))
        record(contentRoot(controller.get()))
        assertTrue(contentRoot(controller.get()).find<VoiceBar>().single().keepScreenOn)
        controller.pause().stop().destroy()
        val root = contentRoot(open(Samples.text(1, Samples.ANNA, "Привет")).get())
        assertTrue("Записано, 0:05" in root.texts(), root.texts().toString())
        assertFalse(root.find<VoiceBar>().single().keepScreenOn)
        root.button("Отправить").performClick()
        assertEquals(1, telegram.sent<TdApi.SendMessage>().size)
        assertTrue(root.find<InkEditText>().single().isShown)
    }

    @Test
    fun `recordings go with the deleted chat`() {
        open(Samples.text(1, Samples.ANNA, "Привет")).also { record(contentRoot(it.get())) }.pause().stop().destroy()
        val path = app.session.unsentVoices.next(Samples.ANNA)!!.path
        File(path).writeText("voice")
        val before = telegram.answer
        telegram.answer = { if (it is TdApi.GetChat) Samples.privateChat().apply { canBeDeletedOnlyForSelf = true } else before(it) }
        val again = Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(app, Samples.ANNA)).setup().get()
        settle(contentRoot(again))
        val delete = contentRoot(again).menuItem("Удалить чат у меня")
        delete.performClick()
        letQuestionBeRead()
        delete.performClick()
        assertTrue(again.isFinishing)
        assertNull(app.session.unsentVoices.next(Samples.ANNA))
        assertFalse(File(path).exists())
    }

    @Test
    fun `a refused voice message comes back`() {
        val root = contentRoot(open(Samples.text(1, Samples.ANNA, "Привет")).get())
        val before = telegram.answer
        telegram.answer = { if (it is TdApi.SendMessage) TdApi.Error(400, "User restricted receiving of voice note messages") else before(it) }
        record(root)
        root.button("Отправить").performClick()
        settle(root)
        assertTrue("Записано, 0:05" in root.texts(), root.texts().toString())
    }

    @Test
    fun `other sound is stopped while recording`() {
        val audio = shadowOf(app.getSystemService(AudioManager::class.java))
        val root = contentRoot(open(Samples.text(1, Samples.ANNA, "Привет")).get())
        record(root)
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE, audio.lastAudioFocusRequest.audioFocusRequest.focusGain)
        root.button("Удалить запись").performClick()
        assertTrue(audio.lastAbandonedAudioFocusRequest != null)
    }

    @Test
    fun `a recording is kept until it is sent and then downloaded to be played`() {
        val kept = VoiceRecorder.folder(app).apply { mkdirs() }.resolve("old.ogg").apply { writeText("x"); setLastModified(0) }
        val mine = Samples.voice(1, Samples.ANNA, Samples.file(5, kept.path))
        val root = contentRoot(open(mine).get())
        record(root)
        root.button("Удалить запись").performClick()
        assertTrue(kept.exists())
        telegram.update(TdApi.UpdateMessageSendSucceeded(mine, 900))
        assertFalse(kept.exists())
        ShadowMediaPlayer.addException(DataSource.toDataSource(kept.path), java.io.IOException())
        settle(root)
        root.voices().single().performClick()
        settle(root)
        telegram.update(TdApi.UpdateFile(Samples.file(5, "/voice/a.ogg")))
        settle(root)
        assertEquals("0:34, играет", root.voices().single().text.toString())
    }

    @Test
    fun `sending while recording sends the new recording and keeps the refused one`() {
        val root = contentRoot(open(Samples.text(1, Samples.ANNA, "Привет")).get())
        var refuse: (() -> Unit)? = null
        telegram.hold = { query, onResult -> (query is TdApi.SendMessage && refuse == null).also { if (it) refuse = { onResult(TdApi.Error(400, "VOICE_FORBIDDEN")) } } }
        record(root, 5)
        root.button("Отправить").performClick()
        record(root, 8)
        refuse!!()
        root.button("Отправить").performClick()
        settle(root)
        val lengths = telegram.sent<TdApi.SendMessage>().map { (it.inputMessageContent as TdApi.InputMessageVoiceNote).voiceNote.duration }
        assertEquals(listOf(5, 8), lengths)
        assertTrue("Записано, 0:05" in root.texts(), root.texts().toString())
    }

    @Test
    fun `an unsent recording outlives the app`() {
        val file = VoiceRecorder.folder(app).apply { mkdirs() }.resolve("1.ogg").apply { writeText("x") }
        UnsentVoices(app).add(Samples.ANNA, Recording(file.path, 5, byteArrayOf(1, -1)))
        val kept = UnsentVoices(app).next(Samples.ANNA)!!
        assertEquals(Triple(file.path, 5, listOf<Byte>(1, -1)), Triple(kept.path, kept.seconds, kept.waveform.toList()))
        file.delete()
        assertEquals(null, UnsentVoices(app).next(Samples.ANNA))
    }

    @Test
    fun `a sent recording is deleted by a path that goes another way`() {
        val sent = VoiceRecorder.folder(app).apply { mkdirs() }.resolve("1.ogg").apply { writeText("x") }
        val link = File(app.cacheDir, "link").toPath()
        Files.createSymbolicLink(link, app.filesDir.toPath())
        VoiceRecorder.delete(app, link.resolve("voice/1.ogg").toString())
        assertFalse(sent.exists())
    }

    @Test
    fun `a refused voice message leaves the answer begun since`() {
        val root = contentRoot(open(Samples.text(1, Samples.ANNA, "Привет"), Samples.text(2, Samples.ANNA, "Ты где?")).get())
        var refuse: (() -> Unit)? = null
        telegram.hold = { query, onResult -> (query is TdApi.SendMessage).also { if (it) refuse = { onResult(TdApi.Error(400, "VOICE_FORBIDDEN")) } } }
        telegram.answer = { if (it is TdApi.GetMessageProperties) TdApi.MessageProperties().apply { canBeReplied = true } else null }
        record(root)
        root.button("Отправить").performClick()
        root.find<io.github.andreygladkov.ink.ui.BubbleView>().last().performLongClick()
        settle(root)
        root.button("Ответить").performClick()
        refuse!!()
        assertTrue("↩ Анна: Ты где?" in root.texts(), root.texts().toString())
    }
}
