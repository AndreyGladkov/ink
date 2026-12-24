package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.windowLeft
import io.github.andreygladkov.inkmusic.TestMusic
import io.github.andreygladkov.inkmusic.TestPlayer
import io.github.andreygladkov.inkmusic.library.Catalog
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.TagIndex
import io.github.andreygladkov.inkmusic.library.Tags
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class ShelfActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val player = TestPlayer()

    @Before fun connect() = TestPlayer.connect(player)

    @After fun disconnect() = TestPlayer.disconnect()

    @Test fun aFolderShowsItsSubfoldersAndTracksAndPlaysEverythingUnderIt() {
        val music = TestMusic(temp.root)
        listOf("Rock/Live/x.mp3", "Rock/01 a.mp3", "Rock/02 b.mp3").forEach { music.write(it) }
        music.choose(context)
        val activity = open(ShelfActivity.folderIntent(context, "Rock"))
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals("Rock", header(activity))
        assertEquals(listOf("Live\u00A0›", "01 a", "02 b"), rows(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        val row = listOf("Назад", "Действия").map { pageButton(activity, it).windowLeft() }
        assertEquals(row.sorted(), row)
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription in setOf("Играть", "Перемешать") })
        contentRoot(activity).menuItem("Играть").performClick()
        assertEquals(listOf("Rock/Live/x.mp3", "Rock/01 a.mp3", "Rock/02 b.mp3"), player.items.map { it.mediaId })
        assertTrue(player.playing)
        assertFalse(player.shuffle)

        contentRoot(activity).menuItem("Перемешать").performClick()
        assertTrue(player.shuffle)
    }

    @Test fun theArrowGoesBack() {
        val music = TestMusic(temp.root)
        music.write("Rock/a.mp3")
        music.choose(context)
        val activity = open(ShelfActivity.folderIntent(context, "Rock"))
        pageButton(activity, "Назад").performClick()
        assertTrue(activity.isFinishing)
        assertTrue(player.items.isEmpty())
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun onASmallScreenInTheLargestTextTheButtonsAndThePageNumberFitTheRow() {
        context.inkPrefs().edit().putFloat(InkStyle.PREF_TEXT_SIZE_SP, InkStyle.TEXT_SIZES_SP.max()).putInt(InkStyle.PREF_WEIGHT, 700).commit()
        val music = TestMusic(temp.root)
        repeat(99) { music.write("Rock/$it.mp3") }
        music.choose(context)
        val activity = open(ShelfActivity.folderIntent(context, "Rock"))
        idleUntil { rows(activity).isNotEmpty() }
        val root = contentRoot(activity)
        val list = root.find<InkPagedList>().single()
        val pages = list.pageCount
        assertTrue(pages >= 10, "$pages")
        pageButton(activity, "Следующая страница").performClick()
        val picture = render(root, SMALL_WIDTH, SMALL_HEIGHT)
        assertPureBlackAndWhite(picture)
        val number = root.find<InkTextView>().single { it.text.toString() == "2 / $pages" }
        assertEquals(1, number.lineCount)
        assertTrue(number.paint.measureText(number.text.toString()) <= number.width, "${number.width}")
        val row = listOf("Назад", "Предыдущая страница", "Следующая страница", "Действия").map { pageButton(activity, it) } + number
        row.sortedBy { it.windowLeft() }.zipWithNext { a, b -> assertTrue(a.windowLeft() + a.width <= b.windowLeft(), "'${a.text}${a.contentDescription}' runs into '${b.text}${b.contentDescription}'") }
        assertTrue(row.maxOf { it.windowLeft() + it.width } <= SMALL_WIDTH)

        root.menuItem("Перемешать")
        root.menuItem("Играть").performClick()
        assertEquals(99, player.items.size)
        assertFalse(player.shuffle)
    }

    @Test fun aPlaylistPlaysTheTracksItNamesInItsOrder() {
        val music = TestMusic(temp.root)
        listOf("Rock/a.mp3", "Jazz/b.mp3").forEach { music.write(it) }
        music.write("Lists/Best.m3u8", "#EXTM3U\n../Jazz/b.mp3\n../Rock/a.mp3\n../Gone/c.mp3\n")
        music.choose(context)
        val activity = open(ShelfActivity.playlistIntent(context, "Lists/Best.m3u8"))
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals("Best", header(activity))
        assertEquals(listOf("b", "a"), rows(activity))

        row(activity, "a").performClick()
        assertEquals(listOf("Jazz/b.mp3", "Rock/a.mp3"), player.items.map { it.mediaId })
        assertEquals(1, player.index)
    }

    @Test fun aPlaylistWithNoTracksInTheFolderSaysSo() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.write("Empty.m3u", "/sdcard/Elsewhere/z.mp3\n")
        music.choose(context)
        val activity = open(ShelfActivity.playlistIntent(context, "Empty.m3u"))
        idleUntil { "Ни одного трека из этого плейлиста нет в папке с музыкой" in texts(activity) }
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Действия" })
    }

    @Test fun thePageRowSitsUnderWhatIsPlaying() {
        val music = TestMusic(temp.root)
        music.write("Rock/a.mp3")
        music.choose(context)
        player.load("Утро")
        val activity = open(ShelfActivity.folderIntent(context, "Rock"))
        idleUntil { contentRoot(activity).find<InkButton>().any { it.isShown && it.text.toString() == "Утро" } }
        val root = contentRoot(activity)
        val last = root.getChildAt(root.childCount - 1) as ViewGroup
        assertTrue(last.find<InkButton>().any { it.contentDescription == "Следующая страница" })
    }

    @Test fun aFolderThatIsGoneClosesTheScreen() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val activity = open(ShelfActivity.folderIntent(context, "Gone"))
        idleUntil { activity.isFinishing }
    }

    @Test fun anArtistListsTheirAlbumsAndPlaysThemAll() {
        tagged()
        val activity = open(ShelfActivity.artistIntent(context, "Кино"))
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals("Кино", header(activity))
        assertEquals(listOf("Группа крови", "Звезда по имени Солнце"), rows(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        contentRoot(activity).menuItem("Играть").performClick()
        assertEquals(listOf("Kino/1988/01.mp3", "Kino/1988/02.mp3", "Kino/1989/01.mp3"), player.items.map { it.mediaId })
        assertEquals("Группа крови", player.items.first().mediaMetadata.title)
    }

    @Test fun anAlbumListsItsTracksInOrderAndATapPlaysFromThere() {
        tagged()
        val catalog = Catalog.of(Libraries.music.cached(MusicFolder(context).tree!!)!!, TagIndex.music.tags)
        val activity = open(ShelfActivity.albumIntent(context, catalog.albums.first().key))
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals("Группа крови", header(activity))
        assertEquals(listOf("Группа крови", "Закрой за мной дверь"), rows(activity))

        row(activity, "Закрой за мной дверь").performClick()
        assertEquals(1, player.index)
        assertEquals(listOf("Kino/1988/01.mp3", "Kino/1988/02.mp3"), player.items.map { it.mediaId })
    }

    @Test fun anArtistNoLongerInTheTagsClosesTheScreen() {
        tagged()
        val activity = open(ShelfActivity.artistIntent(context, "Аквариум"))
        idleUntil { activity.isFinishing }
    }

    private fun tagged(): TestMusic {
        val music = TestMusic(temp.root)
        listOf("Kino/1988/02.mp3", "Kino/1988/01.mp3", "Kino/1989/01.mp3").forEach { music.write(it) }
        music.tag(context, "Kino/1988/01.mp3", Tags(title = "Группа крови", artist = "Кино", album = "Группа крови", trackNumber = 1))
        music.tag(context, "Kino/1988/02.mp3", Tags(title = "Закрой за мной дверь", artist = "Кино", album = "Группа крови", trackNumber = 2))
        music.tag(context, "Kino/1989/01.mp3", Tags(title = "Звезда по имени Солнце", artist = "Кино", album = "Звезда по имени Солнце"))
        music.choose(context)
        var found = false
        Libraries.music.refresh(MusicFolder(context).tree!!) { found = it != null }
        idleUntil { found && !TagIndex.music.isUpdating }
        return music
    }

    private fun open(intent: Intent) = Robolectric.buildActivity(ShelfActivity::class.java, intent).setup().get()

    private fun header(activity: Activity) = contentRoot(activity).find<InkTextView>().first { it.tag == "ink_header_title" }.text.toString()

    private fun texts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun rows(activity: Activity) = contentRoot(activity).find<InkButton>()
        .filter { it.isShown && it.icon == 0 && !it.isBordered && !it.text.isNullOrEmpty() }.map { it.text.toString() }

    private fun row(activity: Activity, text: String) = contentRoot(activity).find<InkButton>().first { it.isShown && it.text.toString() == text }

    private fun pageButton(activity: Activity, description: String) = contentRoot(activity).find<InkButton>().first { it.isShown && it.contentDescription == description }
}
