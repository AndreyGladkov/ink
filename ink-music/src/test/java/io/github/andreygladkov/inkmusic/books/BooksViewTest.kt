package io.github.andreygladkov.inkmusic.books

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.tabBar
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmusic.MainActivity
import io.github.andreygladkov.inkmusic.TestMusic
import io.github.andreygladkov.inkmusic.TestPlayer
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.TagIndex
import io.github.andreygladkov.inkmusic.library.Tags
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class BooksViewTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val player = TestPlayer()

    @Before fun connect() = TestPlayer.connect(player)

    @After fun disconnect() = TestPlayer.disconnect()

    @Test fun withoutABooksFolderTheTabAsksForOneApartFromTheMusic() {
        val books = TestMusic(temp.root, "Книги")
        books.write("Дюна/01.mp3")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        tab(activity, "Книги").performClick()
        idleUntil { header(activity) == "Книги" }
        assertTrue("Выберите папку с аудиокнигами, чтобы их слушать. Каждая вложенная папка — книга." in visibleTexts(activity))
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Поиск" })
        assertPureBlackAndWhite(render(contentRoot(activity)))

        shown(activity, "Выбрать папку…").performClick()
        val asked = shadowOf(activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, asked.intent.action)
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, books.pickResult())

        idleUntil { rows(activity) == listOf("Дюна\nне начата") }
        assertEquals(books.tree, MusicFolder(context, MusicFolder.Kind.BOOKS).tree?.uri)
        assertNull(MusicFolder(context).tree)
        tab(activity, "Папки").performClick()
        idleUntil { header(activity) == "Ink Music" }
        assertTrue("Выберите папку с музыкой, чтобы её слушать." in visibleTexts(activity))
    }

    @Test fun aBookShowsItsAuthorAndHowFarItWasHeardAndATapGoesOnFromThere() {
        val books = TestMusic(temp.root, "Книги")
        listOf("Дюна/1.mp3", "Дюна/2.mp3", "Дюна/3.mp3", "Солярис.m4b").forEach { books.write(it) }
        listOf("Дюна/1.mp3", "Дюна/2.mp3", "Дюна/3.mp3").forEach { books.tag(context, it, Tags(artist = "Фрэнк Герберт", durationMs = 100_000)) }
        books.choose(context, MusicFolder.Kind.BOOKS)
        listenTo("Дюна", listOf("Дюна/1.mp3", "Дюна/2.mp3", "Дюна/3.mp3"), at = 1, positionMs = 50_000, speed = 1.5f)

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        tab(activity, "Книги").performClick()
        idleUntil { !TagIndex.books.isUpdating && rows(activity) == listOf("Дюна\nФрэнк Герберт · гл. 2 из 3 · 50 %", "Солярис\nне начата") }
        assertPureBlackAndWhite(render(contentRoot(activity)))

        shown(activity, "Дюна\nФрэнк Герберт · гл. 2 из 3 · 50 %").performClick()
        assertEquals(listOf("Дюна/1.mp3", "Дюна/2.mp3", "Дюна/3.mp3"), player.items.map { Book.chapterOf(it.mediaId) })
        assertEquals(1, player.index)
        assertEquals(50_000, player.positionMs)
        assertTrue(player.playing)
        assertEquals(PlayerActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun aFinishedBookStartsOver() {
        val books = TestMusic(temp.root, "Книги")
        listOf("Дюна/1.mp3", "Дюна/2.mp3").forEach { books.write(it) }
        books.choose(context, MusicFolder.Kind.BOOKS)
        listenTo("Дюна", listOf("Дюна/1.mp3", "Дюна/2.mp3"), at = 1, positionMs = 200_000, speed = 1.25f, ended = true)

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        tab(activity, "Книги").performClick()
        idleUntil { rows(activity) == listOf("Дюна\nпрослушана") }
        shown(activity, "Дюна\nпрослушана").performClick()
        assertEquals(0, player.index)
        assertEquals(0, player.positionMs)
    }

    @Test fun theBookAlreadyPlayingGoesOnWhereItIs() {
        val books = TestMusic(temp.root, "Книги")
        listOf("Дюна/1.mp3", "Дюна/2.mp3").forEach { books.write(it) }
        books.choose(context, MusicFolder.Kind.BOOKS)
        player.load("1", "2", at = 1, ids = listOf(Book.chapterId("Дюна", "Дюна/1.mp3"), Book.chapterId("Дюна", "Дюна/2.mp3")))
        player.positionMs = 70_000

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        tab(activity, "Книги").performClick()
        idleUntil { "Дюна\nне начата" in rows(activity) }
        shown(activity, "Дюна\nне начата").performClick()
        assertEquals(1, player.index)
        assertEquals(70_000, player.positionMs)
        assertTrue(player.playing)
    }

    private fun listenTo(book: String, chapters: List<String>, at: Int, positionMs: Long, speed: Float, ended: Boolean = false) {
        val earlier = TestPlayer()
        earlier.load(*chapters.toTypedArray(), at = at, ids = chapters.map { Book.chapterId(book, it) })
        earlier.positionMs = positionMs
        earlier.setPlaybackSpeed(speed)
        earlier.ended = ended
        earlier.update()
        BookPlaces(context).save(earlier)
    }

    private fun tab(activity: Activity, label: String) = tabBar(activity).find<InkButton>().single { (it.contentDescription ?: it.text).toString() == label }

    private fun header(activity: Activity) = contentRoot(activity).find<InkTextView>().first { it.tag == "ink_header_title" }.text.toString()

    private fun visibleTexts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun rows(activity: Activity) = contentRoot(activity).find<InkButton>()
        .filter { it.isShown && it.icon == 0 && !it.isBordered && !it.text.isNullOrEmpty() }.map { it.text.toString() }

    private fun shown(activity: Activity, text: String) = contentRoot(activity).find<InkButton>().first { it.isShown && it.text.toString() == text }
}
