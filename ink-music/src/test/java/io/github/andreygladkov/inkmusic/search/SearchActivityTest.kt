package io.github.andreygladkov.inkmusic.search

import android.app.Activity
import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmusic.TestMusic
import io.github.andreygladkov.inkmusic.TestPlayer
import io.github.andreygladkov.inkmusic.browse.ShelfActivity
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.TagIndex
import io.github.andreygladkov.inkmusic.library.Tags
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import java.time.Duration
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
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class SearchActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val player = TestPlayer()

    @Before fun connect() = TestPlayer.connect(player)

    @After fun disconnect() = TestPlayer.disconnect()

    @Test fun findsArtistsThenAlbumsThenTracks() {
        tagged()
        val activity = Robolectric.buildActivity(SearchActivity::class.java).setup().get()
        type(activity, "кин")
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals(listOf("Кино\u00A0›", "Группа крови\nКино", "Группа крови\nКино · Группа крови", "Закрой за мной дверь\nКино · Группа крови"), rows(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        row(activity, "Кино\u00A0›").performClick()
        assertEquals(ShelfActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun aFoundTrackPlaysItsAlbumFromIt() {
        tagged()
        val activity = Robolectric.buildActivity(SearchActivity::class.java).setup().get()
        type(activity, "дверь")
        idleUntil { rows(activity).isNotEmpty() }
        rows(activity).single().let { label -> row(activity, label).performClick() }
        assertEquals(listOf("Kino/01.mp3", "Kino/02.mp3"), player.items.map { it.mediaId })
        assertEquals(1, player.index)
        assertTrue(player.playing)
        assertEquals(PlayerActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun anEmptyFieldSaysWhatCanBeSearched() {
        tagged()
        val activity = Robolectric.buildActivity(SearchActivity::class.java).setup().get()
        idleUntil { contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Исполнитель, альбом или трек" } }
    }

    @Test fun nothingFoundIsSaid() {
        tagged()
        val activity = Robolectric.buildActivity(SearchActivity::class.java).setup().get()
        type(activity, "битлз")
        idleUntil { contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Ничего не найдено" } }
    }

    private fun tagged() {
        val music = TestMusic(temp.root)
        listOf("Kino/01.mp3", "Kino/02.mp3").forEach { music.write(it) }
        music.tag(context, "Kino/01.mp3", Tags(title = "Группа крови", artist = "Кино", album = "Группа крови", trackNumber = 1))
        music.tag(context, "Kino/02.mp3", Tags(title = "Закрой за мной дверь", artist = "Кино", album = "Группа крови", trackNumber = 2))
        music.choose(context)
        var found = false
        Libraries.music.refresh(MusicFolder(context).tree!!) { found = it != null }
        idleUntil { found && !TagIndex.music.isUpdating }
    }

    private fun type(activity: Activity, text: String) {
        contentRoot(activity).find<InkEditText>().single().setText(text)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    private fun rows(activity: Activity) = contentRoot(activity).find<InkButton>()
        .filter { it.isShown && it.icon == 0 && !it.isBordered && !it.text.isNullOrEmpty() }.map { it.text.toString() }

    private fun row(activity: Activity, text: String) = contentRoot(activity).find<InkButton>().first { it.isShown && it.text.toString() == text }
}
