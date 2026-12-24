package io.github.andreygladkov.inkmusic

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.menuButton
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.openMenu
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.selectedTab
import io.github.andreygladkov.ink.tabBar
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.windowLeft
import io.github.andreygladkov.inkmusic.browse.ShelfActivity
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.TagIndex
import io.github.andreygladkov.inkmusic.library.Tags
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import io.github.andreygladkov.inkmusic.search.SearchActivity
import io.github.andreygladkov.inkmusic.settings.SettingsActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class MainActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val player = TestPlayer()

    @Before fun connect() = TestPlayer.connect(player)

    @After fun disconnect() = TestPlayer.disconnect()

    @Test fun withoutAFolderTheUserIsAskedToChooseOne() {
        val music = TestMusic(temp.root, "Музыка")
        music.write("Song.mp3")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertTrue("Выберите папку с музыкой, чтобы её слушать." in visibleTexts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
        assertEquals(emptySet(), pageRowActions(activity))

        button(activity, "Выбрать папку…").performClick()
        val asked = shadowOf(activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, asked.intent.action)
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, music.pickResult())

        idleUntil { "Song" in rows(activity) }
        assertEquals("Папки", selectedTab(activity))
        assertEquals(setOf("Играть", "Действия"), pageRowActions(activity))
        tab(activity, "Книги").performClick()
        idleUntil { selectedTab(activity) == "Книги" && pageRowActions(activity).isEmpty() }
    }

    private fun pageRowActions(activity: Activity) = contentRoot(activity).find<InkButton>().filter { it.isShown }
        .mapNotNull { it.contentDescription?.toString() }.filter { it in setOf("Играть", "Действия", "Перечитать библиотеку") }.toSet()

    @Test fun foldersComeFirstThenPlaylistsThenTracks() {
        val music = TestMusic(temp.root)
        listOf("Rock/a.mp3", "Jazz/b.flac", "Mix.m3u", "10 Ten.mp3", "02 Two.mp3", "Covers/cover.jpg", "notes.txt").forEach { music.write(it) }
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals(listOf("Jazz\u00A0›", "Rock\u00A0›", "› Mix", "02 Two", "10 Ten"), rows(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        row(activity, "Rock\u00A0›").performClick()
        assertEquals(ShelfActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        row(activity, "› Mix").performClick()
        assertEquals(ShelfActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun rowsAreShorterThanAPlainButton() {
        val music = TestMusic(temp.root)
        listOf("Rock/a.mp3", "02 Two.mp3").forEach { music.write(it) }
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        render(contentRoot(activity))
        val plain = (InkButton.MIN_HEIGHT_DP * activity.resources.displayMetrics.density).toInt()
        assertTrue(row(activity, "02 Two").height in 1 until plain)
    }

    @Test fun playQueuesTheWholeFolderInItsOrderAndShuffleShufflesIt() {
        val music = TestMusic(temp.root)
        listOf("Rock/a.mp3", "Jazz/b.flac", "02 Two.mp3").forEach { music.write(it) }
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }

        contentRoot(activity).menuButton("Играть").performClick()
        assertEquals(listOf("Jazz/b.flac", "Rock/a.mp3", "02 Two.mp3"), player.items.map { it.mediaId })
        assertTrue(player.playing)
        assertFalse(player.shuffle)
        assertEquals(PlayerActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)

        contentRoot(activity).menuItem("Перемешать").performClick()
        assertTrue(player.shuffle)
        assertEquals(3, player.items.size)
    }

    @Test fun aTrackPlaysItsOwnFolderFromIt() {
        val music = TestMusic(temp.root)
        listOf("Rock/a.mp3", "01 One.mp3", "02 Two.mp3", "03 Three.mp3").forEach { music.write(it) }
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }

        row(activity, "02 Two").performClick()
        assertEquals(listOf("01 One.mp3", "02 Two.mp3", "03 Three.mp3"), player.items.map { it.mediaId })
        assertEquals(1, player.index)
        assertTrue(player.playing)
    }

    @Test fun theBarAtTheBottomShowsWhatPlaysAndPausesIt() {
        val music = TestMusic(temp.root)
        music.write("Song.mp3")
        music.choose(context)
        player.load("Утро", "Вечер")
        player.play()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }

        assertTrue(contentRoot(activity).find<InkButton>().any { it.isShown && it.text.toString() == "Утро" })
        val pause = contentRoot(activity).find<InkButton>().first { it.isShown && it.contentDescription == "Пауза" }
        assertPureBlackAndWhite(render(contentRoot(activity)))
        pause.performClick()
        assertFalse(player.playing)
        idleUntil { contentRoot(activity).find<InkButton>().any { it.isShown && it.contentDescription == "Играть" } }
        contentRoot(activity).find<InkButton>().first { it.isShown && it.contentDescription == "Следующий" }.performClick()
        idleUntil { contentRoot(activity).find<InkButton>().any { it.isShown && it.text.toString() == "Вечер" } }
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Следующий" })
        contentRoot(activity).find<InkButton>().first { it.isShown && it.contentDescription == "Предыдущий" }.performClick()
        idleUntil { contentRoot(activity).find<InkButton>().any { it.isShown && it.text.toString() == "Утро" } }
    }

    @Test fun aFolderThatCannotBeReadAsksToChooseAgain() {
        val music = TestMusic(temp.root)
        music.choose(context)
        music.root.deleteRecursively()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { "Папка с музыкой недоступна. Выберите её снова." in visibleTexts(activity) }
        assertTrue(button(activity, "Выбрать папку…").isShown)
    }

    @Test fun artistsAndAlbumsComeFromTheTagsAndTheLastTabIsRemembered() {
        val music = TestMusic(temp.root)
        listOf("Kino/01.mp3", "Kino/02.mp3", "Mix/a.mp3", "Mix/b.mp3").forEach { music.write(it) }
        music.tag(context, "Kino/01.mp3", Tags(title = "Группа крови", artist = "Кино", album = "Группа крови"))
        music.tag(context, "Kino/02.mp3", Tags(title = "Закрой за мной дверь", artist = "Кино", album = "Группа крови"))
        music.tag(context, "Mix/a.mp3", Tags(artist = "Sting", album = "Сборник"))
        music.tag(context, "Mix/b.mp3", Tags(artist = "Adele", album = "Сборник"))
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() && !TagIndex.music.isUpdating }

        tab(activity, "Исполнители").performClick()
        idleUntil { selectedTab(activity) == "Исполнители" }
        assertEquals(listOf("Кино\u00A0›"), rows(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
        row(activity, "Кино\u00A0›").performClick()
        assertEquals(ShelfActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)

        tab(activity, "Альбомы").performClick()
        idleUntil { selectedTab(activity) == "Альбомы" }
        assertEquals(listOf("Группа крови\nКино", "Сборник\nРазные исполнители"), rows(activity))

        val again = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { selectedTab(again) == "Альбомы" }
    }

    @Test fun thePageRowHoldsPlaySettingsAndTheOtherActionsUnderTheTabs() {
        val music = TestMusic(temp.root)
        music.write("Song.mp3")
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        val root = contentRoot(activity)
        render(root)
        val shown = listOf("Играть", "Настройки", "Действия").map(root::menuButton)
        val left = shown.map { it.windowLeft() }
        assertEquals(left.sorted(), left)
        val tabs = root.find<InkTabBar<*>>().single()
        assertTrue(shown.all { IntArray(2).also(it::getLocationInWindow)[1] > IntArray(2).also(tabs::getLocationInWindow)[1] })
        assertEquals(listOf("Перемешать", "Поиск", "Перечитать библиотеку"), root.openMenu().map { it.text.toString() })
        shown[1].performClick()
        assertEquals(SettingsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun onlyTheFoldersPlayFromTheirPageRow() {
        val music = TestMusic(temp.root)
        music.write("Song.mp3")
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        tab(activity, "Альбомы").performClick()
        idleUntil { selectedTab(activity) == "Альбомы" }
        val root = contentRoot(activity)
        assertTrue(root.find<InkButton>().none { it.isShown && it.contentDescription == "Играть" })
        assertEquals(listOf("Поиск", "Перечитать библиотеку"), root.openMenu().map { it.text.toString() })
    }

    @Test fun theSearchActionOpensSearch() {
        val music = TestMusic(temp.root)
        music.write("Song.mp3")
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        contentRoot(activity).menuItem("Поиск").performClick()
        assertEquals(SearchActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun aNewFileShowsOnlyAfterTheLibraryIsReadAgain() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val first = Robolectric.buildActivity(MainActivity::class.java).setup()
        idleUntil { rows(first.get()).isNotEmpty() }
        first.pause().stop().destroy()
        music.write("b.mp3")

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() && !Libraries.music.isWalking }
        assertEquals(listOf("a"), rows(activity))

        val menu = contentRoot(activity).menuButton("Действия")
        contentRoot(activity).menuItem("Перечитать библиотеку").performClick()
        assertTrue(menu.isSelected)
        idleUntil { !Libraries.music.isWalking && !TagIndex.music.isUpdating }
        assertEquals(listOf("a", "b"), rows(activity))
        assertFalse(menu.isSelected)
    }

    @Test fun aChangedFolderOffersToBeReadAgain() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        player.load("Утро")
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        idleUntil { rows(activity).isNotEmpty() }
        assertFalse(button(activity, OFFER).isShown)
        controller.pause().stop()
        music.write("b.mp3")
        music.root.setLastModified(1_000_000)

        controller.start().resume()
        idleUntil { button(activity, OFFER).isShown }
        assertEquals(listOf("a"), rows(activity) - "Утро")
        val root = contentRoot(activity)
        val picture = render(root, root.width, root.height)
        assertPureBlackAndWhite(picture)

        button(activity, OFFER).performClick()
        assertFalse(button(activity, OFFER).isShown)
        idleUntil { !Libraries.music.isWalking && !TagIndex.music.isUpdating }
        assertEquals(listOf("a", "b"), rows(activity) - "Утро")
        assertFalse(button(activity, OFFER).isShown)
    }

    @Test fun changedBooksAreReadAgainWithoutAMusicFolder() {
        val books = TestMusic(temp.root, "Books")
        books.write("Dune/1.mp3")
        books.choose(context, MusicFolder.Kind.BOOKS)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        idleUntil { !Libraries.books.isWalking && !TagIndex.books.isUpdating }
        controller.pause().stop()
        books.write("Solaris/1.mp3")
        books.root.setLastModified(1_000_000)

        controller.start().resume()
        idleUntil { button(activity, OFFER).isShown }
        button(activity, OFFER).performClick()
        idleUntil { !Libraries.books.isWalking && !TagIndex.books.isUpdating }
        assertEquals(2, Libraries.books.cached(MusicFolder(context, MusicFolder.Kind.BOOKS).tree!!)!!.tracks.size)
        assertFalse(button(activity, OFFER).isShown)
    }

    private fun tab(activity: Activity, label: String) = tabBar(activity).find<InkButton>().single { (it.contentDescription ?: it.text).toString() == label }


    private fun visibleTexts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun rows(activity: Activity) = contentRoot(activity).find<InkButton>()
        .filter { it.isShown && it.icon == 0 && !it.isBordered && !it.text.isNullOrEmpty() }.map { it.text.toString() }

    private fun row(activity: Activity, text: String) = contentRoot(activity).find<InkButton>().first { it.isShown && it.text.toString() == text }

    private fun button(activity: Activity, label: String) = contentRoot(activity).find<InkButton>().first { it.text.toString() == label }

    private companion object {
        const val OFFER = "Папка изменилась. Перечитать"
    }
}
