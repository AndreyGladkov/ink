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
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmusic.browse.FolderActivity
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

        button(activity, "Выбрать папку…").performClick()
        val asked = shadowOf(activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, asked.intent.action)
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, music.pickResult())

        idleUntil { "Song" in rows(activity) }
        assertEquals("Музыка", header(activity))
    }

    @Test fun foldersComeFirstThenPlaylistsThenTracks() {
        val music = TestMusic(temp.root)
        listOf("Rock/a.mp3", "Jazz/b.flac", "Mix.m3u", "10 Ten.mp3", "02 Two.mp3", "Covers/cover.jpg", "notes.txt").forEach { music.write(it) }
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals(listOf("Jazz ›", "Rock ›", "› Mix", "02 Two", "10 Ten"), rows(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        row(activity, "Rock ›").performClick()
        assertEquals(FolderActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        row(activity, "› Mix").performClick()
        assertEquals(FolderActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun playQueuesTheWholeFolderInItsOrderAndShuffleShufflesIt() {
        val music = TestMusic(temp.root)
        listOf("Rock/a.mp3", "Jazz/b.flac", "02 Two.mp3").forEach { music.write(it) }
        music.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }

        button(activity, "Играть").performClick()
        assertEquals(listOf("Jazz/b.flac", "Rock/a.mp3", "02 Two.mp3"), player.items.map { it.mediaId })
        assertTrue(player.playing)
        assertFalse(player.shuffle)
        assertEquals(PlayerActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)

        button(activity, "Перемешать").performClick()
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
    }

    @Test fun aFolderThatCannotBeReadAsksToChooseAgain() {
        val music = TestMusic(temp.root)
        music.choose(context)
        music.root.deleteRecursively()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { "Папка с музыкой недоступна. Выберите её снова." in visibleTexts(activity) }
        assertTrue(button(activity, "Выбрать папку…").isShown)
    }

    private fun header(activity: Activity) = contentRoot(activity).find<InkTextView>().first { it.tag == "ink_header_title" }.text.toString()

    private fun visibleTexts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun rows(activity: Activity) = contentRoot(activity).find<InkButton>()
        .filter { it.isShown && it.icon == 0 && !it.isBordered && !it.text.isNullOrEmpty() }.map { it.text.toString() }

    private fun row(activity: Activity, text: String) = contentRoot(activity).find<InkButton>().first { it.isShown && it.text.toString() == text }

    private fun button(activity: Activity, label: String) = contentRoot(activity).find<InkButton>().first { it.text.toString() == label }
}
