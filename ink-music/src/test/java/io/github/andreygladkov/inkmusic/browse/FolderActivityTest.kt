package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmusic.TestMusic
import io.github.andreygladkov.inkmusic.TestPlayer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class FolderActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val player = TestPlayer()

    @Before fun connect() = TestPlayer.connect(player)

    @After fun disconnect() = TestPlayer.disconnect()

    @Test fun aFolderShowsItsSubfoldersAndTracksAndPlaysEverythingUnderIt() {
        val music = TestMusic(temp.root)
        listOf("Rock/Live/x.mp3", "Rock/01 a.mp3", "Rock/02 b.mp3").forEach { music.write(it) }
        music.choose(context)
        val activity = open(FolderActivity.folderIntent(context, "Rock"))
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals("Rock", header(activity))
        assertEquals(listOf("Live ›", "01 a", "02 b"), rows(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        button(activity, "Играть").performClick()
        assertEquals(listOf("Rock/Live/x.mp3", "Rock/01 a.mp3", "Rock/02 b.mp3"), player.items.map { it.mediaId })
        assertTrue(player.playing)
    }

    @Test fun aPlaylistPlaysTheTracksItNamesInItsOrder() {
        val music = TestMusic(temp.root)
        listOf("Rock/a.mp3", "Jazz/b.mp3").forEach { music.write(it) }
        music.write("Lists/Best.m3u8", "#EXTM3U\n../Jazz/b.mp3\n../Rock/a.mp3\n../Gone/c.mp3\n")
        music.choose(context)
        val activity = open(FolderActivity.playlistIntent(context, "Lists/Best.m3u8"))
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
        val activity = open(FolderActivity.playlistIntent(context, "Empty.m3u"))
        idleUntil { "Ни одного трека из этого плейлиста нет в папке с музыкой" in texts(activity) }
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.text.toString() == "Играть" })
    }

    @Test fun aFolderThatIsGoneClosesTheScreen() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val activity = open(FolderActivity.folderIntent(context, "Gone"))
        idleUntil { activity.isFinishing }
    }

    private fun open(intent: android.content.Intent) = Robolectric.buildActivity(FolderActivity::class.java, intent).setup().get()

    private fun header(activity: Activity) = contentRoot(activity).find<InkTextView>().first { it.tag == "ink_header_title" }.text.toString()

    private fun texts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun rows(activity: Activity) = contentRoot(activity).find<InkButton>()
        .filter { it.isShown && it.icon == 0 && !it.isBordered && !it.text.isNullOrEmpty() }.map { it.text.toString() }

    private fun row(activity: Activity, text: String) = contentRoot(activity).find<InkButton>().first { it.isShown && it.text.toString() == text }

    private fun button(activity: Activity, label: String) = contentRoot(activity).find<InkButton>().first { it.text.toString() == label }
}
