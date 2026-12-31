package io.github.andreygladkov.inkchats

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Size
import android.view.MotionEvent
import android.view.View
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.R as InkR
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.pixels
import io.github.andreygladkov.ink.ui.BubbleView
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.media.DocumentRow
import io.github.andreygladkov.inkchats.media.Part
import io.github.andreygladkov.inkchats.media.PhotoActivity
import io.github.andreygladkov.inkchats.media.PhotoPreview
import io.github.andreygladkov.inkchats.media.Pictures
import io.github.andreygladkov.inkchats.media.SavedFiles
import io.github.andreygladkov.inkchats.media.StickerPreview
import io.github.andreygladkov.inkchats.media.ZoomView
import org.drinkless.tdlib.TdApi
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestChatsApp::class, qualifiers = A9_QUALIFIERS)
class MediaTest {
    private val app = TestChatsApp.get()
    private val telegram = TestChatsApp.connected()

    /** FileProvider remembers its folders for the whole process, while Robolectric gives every test new ones. */
    @Before
    fun forgetFolders() {
        val folders = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>
        folders.clear()
    }

    private fun open(vararg stored: TdApi.Message): Activity {
        telegram.update(TdApi.UpdateUser(Samples.user(Samples.ANNA, "Анна")))
        telegram.update(TdApi.UpdateNewChat(Samples.privateChat()))
        telegram.authorize(TdApi.AuthorizationStateReady())
        telegram.answer = { query ->
            when (query) {
                is TdApi.GetChatHistory -> Samples.history(query, stored.toList())
                is TdApi.GetMessage -> stored.find { it.id == query.messageId }
                is TdApi.DownloadFile -> Samples.file(query.fileId, isLoading = true)
                else -> null
            }
        }
        return Robolectric.buildActivity(ChatActivity::class.java, ChatActivity.intent(app, Samples.ANNA)).setup().get().also(::settle)
    }

    private fun settle(activity: Activity) = settlePictures().also { drawn(contentRoot(activity)) }

    /** Files are read and written on threads of their own, which a busy computer may hold back for long. */
    private fun settle(isDone: () -> Boolean) {
        val deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos()
        do {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(5)
        } while (!isDone() && System.nanoTime() < deadline)
    }

    /** Pictures are read one after another, so the answer about one asked for last comes after all the others. */
    private fun settlePictures() = repeat(3) {
        var isAnswered = false
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        Pictures.load(File(app.cacheDir, "none").path, Size(1, 1)) { isAnswered = true }
        settle { isAnswered }
    }

    private fun stored(name: String, write: (File) -> Unit) = File(app.filesDir, "td/files/$name").apply {
        parentFile!!.mkdirs()
        write(this)
    }

    private fun jpeg(name: String, width: Int, height: Int) = stored(name) { file ->
        val bitmap = createBitmap(width, height)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawRect(0f, 0f, width / 2f, height / 2f, Paint().apply { color = Color.BLACK })
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }.path

    private fun downloads() = telegram.sent<TdApi.DownloadFile>().map { it.fileId }

    private fun Activity.document() = contentRoot(this).find<DocumentRow>().single()

    private fun Activity.documentButton() = document().find<InkButton>().first()

    private fun View.blackShare(): Float {
        val bitmap = createBitmap(width, height).also { draw(Canvas(it).apply { drawColor(Color.WHITE) }) }
        assertPureBlackAndWhite(bitmap)
        return bitmap.pixels().count { it == Color.BLACK }.toFloat() / (width * height)
    }

    @Test
    fun `a sticker comes by itself and is drawn without a frame`() {
        val activity = open(Samples.sticker(1, Samples.ANNA))
        assertEquals(listOf(7), downloads())
        assertTrue(contentRoot(activity).find<BubbleView>().isEmpty())
        val empty = contentRoot(activity).find<PhotoPreview>().single()
        assertEquals("[Стикер] 😀", contentRoot(activity).find<StickerPreview>().single().contentDescription)
        assertTrue(emoji(activity).isShown)
        assertEquals(0f, empty.blackShare())
        val path = stored("a.webp") { file ->
            val bitmap = createBitmap(512, 512)
            Canvas(bitmap).drawRect(128f, 128f, 384f, 384f, Paint().apply { color = Color.BLACK })
            @Suppress("DEPRECATION")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP, 100, it) }
        }.path
        telegram.update(TdApi.UpdateFile(Samples.file(7, path)))
        settle(activity)
        assertEquals(0.25f, contentRoot(activity).find<StickerPreview>().single().blackShare(), 0.02f)
        assertFalse(emoji(activity).isShown)
    }

    private fun emoji(activity: Activity) = contentRoot(activity).find<StickerPreview>().single().find<InkTextView>().single()

    @Test
    fun `a sticker that cannot be read keeps its emoji`() {
        val activity = open(Samples.sticker(1, Samples.ANNA))
        telegram.update(TdApi.UpdateFile(Samples.file(7, stored("broken.webp") { it.writeText("no picture") }.path)))
        settle(activity)
        assertTrue(emoji(activity).isShown)
        assertTrue(contentRoot(activity).find<StickerPreview>().single().blackShare() > 0.01f)
    }

    @Test
    fun `an animated sticker is shown by its thumbnail, or named when it has none to draw`() {
        val still = TdApi.Thumbnail(TdApi.ThumbnailFormatWebp(), 128, 128, Samples.file(8))
        val activity = open(Samples.sticker(1, Samples.ANNA, TdApi.StickerFormatTgs(), still),
            Samples.sticker(2, Samples.ANNA, TdApi.StickerFormatWebm()))
        assertEquals(listOf(8), downloads())
        assertEquals(1, contentRoot(activity).find<PhotoPreview>().size)
        assertEquals(listOf("[Стикер] 😀"), contentRoot(activity).find<BubbleView>().map { it.text.toString() })
    }

    @Test
    fun `a held sticker is deleted, and a refusal is told`() {
        val activity = open(Samples.sticker(1, Samples.ANNA))
        val before = telegram.answer
        telegram.answer = {
            when (it) {
                is TdApi.GetMessageProperties -> TdApi.MessageProperties().apply { canBeDeletedForAllUsers = true }
                is TdApi.DeleteMessages -> TdApi.Error(400, "MESSAGE_DELETE_FORBIDDEN")
                else -> before(it)
            }
        }
        contentRoot(activity).find<PhotoPreview>().single().performLongClick()
        shadowOf(Looper.getMainLooper()).idle()
        contentRoot(activity).menuItem("Точно удалить?", "Удалить у всех").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1L, telegram.sent<TdApi.DeleteMessages>().single().messageIds.single())
        assertEquals("MESSAGE_DELETE_FORBIDDEN", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `a photo on the page comes by itself in black and white`() {
        val activity = open(Samples.photo(1, Samples.ANNA, TdApi.FormattedText("Море", emptyArray())))
        assertEquals(listOf(1), downloads())
        assertEquals(listOf("Море"), contentRoot(activity).find<BubbleView>().map { it.text.toString() })
        val empty = contentRoot(activity).find<PhotoPreview>().single()
        val size = empty.width to empty.height
        assertTrue(empty.blackShare() < 0.05f)
        telegram.update(TdApi.UpdateFile(Samples.file(1, jpeg("a.jpg", 800, 600))))
        settle(activity)
        settle(activity)
        val preview = contentRoot(activity).find<PhotoPreview>().single()
        assertEquals(size, preview.width to preview.height)
        assertTrue(preview.blackShare() in 0.2f..0.35f, preview.blackShare().toString())
        assertEquals(listOf(1), downloads())
    }

    @Test
    fun `a photo without words has no empty bubble`() {
        val root = contentRoot(open(Samples.photo(1, Samples.ANNA)))
        assertEquals(0, root.find<BubbleView>().size)
    }

    @Test
    fun `progress of a download does not redraw the page`() {
        val activity = open(Samples.document(1, Samples.ANNA, "Договор.pdf"))
        activity.documentButton().performClick()
        settle(activity)
        val row = activity.document()
        assertTrue("скачивается" in activity.documentButton().text)
        assertEquals(InkR.drawable.ic_stop, activity.documentButton().icon)
        repeat(5) { telegram.update(TdApi.UpdateFile(Samples.file(3, isLoading = true))) }
        settle(activity)
        assertEquals(row, activity.document())
        activity.documentButton().performClick()
        assertEquals(3, telegram.sent<TdApi.CancelDownloadFile>().single().fileId)
    }

    @Test
    fun `a pdf is downloaded by a tap and opened by the next one`() {
        val activity = open(Samples.document(1, Samples.ANNA, "Договор.pdf"))
        assertTrue(downloads().isEmpty())
        assertTrue(activity.documentButton().text.startsWith("Договор.pdf\n"))
        assertEquals(1, activity.document().find<InkButton>().size)
        activity.documentButton().performClick()
        assertEquals(listOf(3), downloads())
        telegram.update(TdApi.UpdateFile(Samples.file(3, stored("documents/Договор.pdf") { it.writeText("pdf") }.path)))
        settle(activity)
        assertPureBlackAndWhite(drawn(contentRoot(activity)))
        activity.documentButton().performClick()
        val sent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW to "application/pdf", sent.action to sent.type)
        assertEquals("content", sent.data!!.scheme)
        assertTrue(sent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals("pdf", app.contentResolver.openInputStream(sent.data!!)!!.use { it.readBytes().decodeToString() })
    }

    @Test
    fun `a file nothing opens is said so`() {
        shadowOf(app).checkActivities(true)
        val file = Samples.file(3, stored("a.xyz") { it.writeText("x") }.path)
        val activity = open(Samples.document(1, Samples.ANNA, "a.xyz", file, ""))
        activity.documentButton().performClick()
        assertEquals("Нет приложения для этого файла. Сохраните его в «Загрузки»", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `a file its author protects is neither opened elsewhere nor saved`() {
        val file = Samples.file(3, stored("b.pdf") { it.writeText("x") }.path)
        val activity = open(Samples.document(1, Samples.ANNA, "b.pdf", file).apply { canBeSaved = false })
        assertEquals(1, activity.document().find<InkButton>().size)
        activity.documentButton().performClick()
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("Автор запретил сохранять и открывать это в других приложениях", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `a failed download is said`() {
        val activity = open(Samples.document(1, Samples.ANNA, "Договор.pdf"))
        telegram.answer = { if (it is TdApi.DownloadFile) TdApi.Error(400, "no") else null }
        activity.documentButton().performClick()
        assertEquals("Не удалось скачать файл", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `a file is copied to downloads whole`() {
        val downloads = Robolectric.buildContentProvider(FakeDownloads::class.java).create(ProviderInfo().apply { authority = MediaStore.AUTHORITY }).get()
        val file = Samples.file(3, stored("Договор.pdf") { it.writeText("договор") }.path)
        val activity = open(Samples.document(1, Samples.ANNA, "Договор.pdf", file))
        activity.document().find<InkButton>().single { it.contentDescription == "Сохранить в «Загрузки»" }.performClick()
        settle { ShadowToast.getTextOfLatestToast() != null }
        assertEquals("Сохранено в «Загрузки»", ShadowToast.getTextOfLatestToast())
        assertEquals("договор", downloads.file.readText())
        assertEquals("Договор.pdf", downloads.values.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertEquals(0, downloads.values.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
    }

    @Test
    fun `a copy that fails leaves nothing behind`() {
        val downloads = Robolectric.buildContentProvider(FakeDownloads::class.java).create(ProviderInfo().apply { authority = MediaStore.AUTHORITY }).get()
        var isSaved: Boolean? = null
        SavedFiles.save(app, File(app.filesDir, "gone.pdf").path, "application/pdf") { isSaved = it }
        settle { isSaved != null }
        assertEquals(false, isSaved)
        assertTrue(downloads.isDeleted)
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `a long file name fits a small screen`() {
        val file = Samples.file(3, stored("c.pdf") { it.writeText("x") }.path)
        val activity = open(Samples.document(1, Samples.ANNA, "Очень длинное название договора аренды квартиры на улице.pdf", file))
        val root = contentRoot(activity)
        assertDrawnBlackAndWhite(root)
        val row = activity.document()
        assertTrue(row.width < root.width)
        row.find<InkButton>().forEach { assertTrue(it.width > 0 && it.left >= 0 && it.right <= row.width) }
    }

    private fun photoScreen(): Activity {
        val chat = open(Samples.photo(1, Samples.ANNA))
        contentRoot(chat).find<PhotoPreview>().single().performClick()
        return Robolectric.buildActivity(PhotoActivity::class.java, shadowOf(chat).nextStartedActivity).setup().get().also(::settle)
    }

    private fun ZoomView.swipe(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, fromX, fromY, 0))
        dispatchTouchEvent(MotionEvent.obtain(0, 50, MotionEvent.ACTION_UP, toX, toY, 0))
        settlePictures()
    }

    @Test
    fun `the full photo is loaded, brought closer by a tap and moved by a swipe`() {
        val activity = photoScreen()
        assertEquals(2, downloads().last())
        val root = contentRoot(activity)
        assertTrue(root.find<InkTextView>().any { it.isShown && it.text.toString() == "Загрузка…" })
        telegram.update(TdApi.UpdateFile(Samples.file(2, jpeg("full.jpg", 1600, 1200))))
        settle(activity)
        assertFalse(root.find<InkTextView>().any { it.isShown && it.text.toString() == "Загрузка…" })
        val photo = root.find<ZoomView>().single()
        val whole = photo.blackShare()
        assertTrue(whole > 0.05f)
        photo.swipe(photo.width / 4f, photo.height / 2f - 100, photo.width / 4f, photo.height / 2f - 100)
        assertTrue(photo.part.side < 1f)
        assertTrue(photo.blackShare() > whole)
        val before = photo.part
        photo.swipe(600f, 800f, 200f, 800f)
        assertTrue(photo.part.left > before.left && photo.part.top == before.top)
        photo.swipe(400f, 800f, 400f, 800f)
        assertEquals(Part.WHOLE, photo.part)
    }

    @Test
    fun `a full photo whose download breaks off is said so`() {
        val activity = photoScreen()
        telegram.update(TdApi.UpdateFile(Samples.file(2)))
        assertTrue(contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Не удалось загрузить фото" })
    }

    @Test
    fun `a view-once photo waits for a tap`() {
        val chat = open(Samples.photo(1, Samples.ANNA).apply { (content as TdApi.MessagePhoto).isSecret = true })
        assertTrue(downloads().isEmpty())
        assertEquals(0, contentRoot(chat).find<PhotoPreview>().size)
        contentRoot(chat).find<InkButton>().single { it.text.toString() == "Скрытое фото. Показать" }.performClick()
        val photo = Robolectric.buildActivity(PhotoActivity::class.java, shadowOf(chat).nextStartedActivity).setup().get()
        settle(photo)
        assertEquals(listOf(2), downloads())
        assertTrue(telegram.sent<TdApi.OpenMessageContent>().isEmpty())
        telegram.update(TdApi.UpdateFile(Samples.file(2, jpeg("once.jpg", 1600, 1200))))
        settle(photo)
        assertEquals(1L, telegram.sent<TdApi.OpenMessageContent>().single().messageId)
    }

    @Test
    fun `a photo that failed is asked for again after a pause and not at once`() {
        val activity = open(Samples.photo(1, Samples.ANNA))
        telegram.update(TdApi.UpdateFile(Samples.file(1)))
        settle(activity)
        assertEquals(listOf(1), downloads())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31))
        telegram.update(TdApi.UpdateFile(Samples.file(1, isLoading = true)))
        settle(activity)
        telegram.update(TdApi.UpdateFile(Samples.file(1)))
        settle(activity)
        assertEquals(listOf(1, 1), downloads())
    }

    @Test
    fun `a photo that is not a picture is said so`() {
        val activity = photoScreen()
        telegram.update(TdApi.UpdateFile(Samples.file(2, stored("bad.jpg") { it.writeText("x") }.path)))
        settle { contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Не удалось загрузить фото" } }
        assertNotNull(contentRoot(activity).find<InkTextView>().singleOrNull { it.isShown && it.text.toString() == "Не удалось загрузить фото" })
    }

    @Test
    fun `a part of a photo stays inside it`() {
        assertEquals(Part(0.6f, 0f, 0.4f), Part.around(1f, 0f, 0.4f))
        assertEquals(Part(0f, 0.6f, 0.4f), Part(0.1f, 0.5f, 0.4f).moved(-1f, 1f))
        Part(0.6f, 0.6f, 0.4f).of(3, 1).let { assertTrue(it.width() > 0 && it.height() > 0 && it.right <= 3 && it.bottom <= 1) }
    }

    @Test
    fun `a file of no known type goes by its name`() {
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("pdf", "application/pdf")
        assertEquals("application/pdf", SavedFiles.typeOf("/a/report.PDF", "application/octet-stream"))
        assertEquals("application/octet-stream", SavedFiles.typeOf("/a/report.zzz", "application/octet-stream"))
        assertEquals("text/plain", SavedFiles.typeOf("/a/report.pdf", "text/plain"))
    }
}

class FakeDownloads : ContentProvider() {
    val file: File = File.createTempFile("download", null).apply { deleteOnExit() }
    val values = ContentValues()
    var isDeleted = false

    override fun onCreate() = true

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        this.values.putAll(values)
        return Uri.withAppendedPath(uri, "1")
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int {
        this.values.putAll(values)
        return 1
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
        isDeleted = true
        return 1
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?) = null

    override fun getType(uri: Uri) = null
}
