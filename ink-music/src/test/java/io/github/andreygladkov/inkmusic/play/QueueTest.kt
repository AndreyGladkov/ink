package io.github.andreygladkov.inkmusic.play

import android.app.Application
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkmusic.TestMusic
import io.github.andreygladkov.inkmusic.TestPlayer
import io.github.andreygladkov.inkmusic.library.Catalog
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.Tags
import io.github.andreygladkov.inkmusic.library.Track
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class QueueTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun itemsCarryTheirUriAlsoAsTheRequestUriForTheSession() {
        val music = TestMusic(temp.root)
        val tree = music.treeOf(context)
        val track = Track("Rock/One.mp3", "doc")
        val item = Queue.items(tree, Catalog(Library("Music", listOf("Rock"), listOf(track)), emptyMap()), listOf(track)).single()
        assertEquals("Rock/One.mp3", item.mediaId)
        assertEquals(item.localConfiguration?.uri, item.requestMetadata.mediaUri)
        assertEquals("One", item.mediaMetadata.displayTitle)
        assertNull(item.mediaMetadata.artworkUri)
    }

    @Test fun itemsAreNamedByTheirTagsAndShowTheirFoldersCover() {
        val tree = TestMusic(temp.root).treeOf(context)
        val track = Track("Rock/CD1/01.mp3", "track")
        val library = Library("Music", listOf("Rock", "Rock/CD1"), listOf(track), covers = mapOf("Rock" to "cover"))
        val tags = mapOf(track.path to Tags(title = "Утро", artist = "Шишкин", albumArtist = "Шишкин и друзья", album = "Лес"))
        val metadata = Queue.items(tree, Catalog(library, tags), listOf(track)).single().mediaMetadata
        assertEquals("Утро", metadata.title)
        assertEquals("Утро", metadata.displayTitle)
        assertEquals("Шишкин", metadata.artist)
        assertEquals("Шишкин и друзья", metadata.albumArtist)
        assertEquals("Лес", metadata.albumTitle)
        assertEquals(tree.documentUri("cover"), metadata.artworkUri)
    }

    @Test fun anItemWithoutANameIsCalledByItsFile() {
        val item = MediaItem.Builder().setMediaId("Rock/01 Утро.mp3").build()
        assertEquals("01 Утро", Queue.title(item, null))
        assertEquals("", Queue.title(null, null))
    }

    @Test fun playingStartsWhereAskedAndShuffleIsSetOnlyWhenGiven() {
        val player = TestPlayer().apply { load("x") }
        val items = TestPlayer().apply { load("a", "b", "c") }.items
        Queue.play(player, items, 2)
        assertEquals(2, player.index)
        assertTrue(player.playing && player.prepared)
        Queue.play(player, items, 0, shuffle = true)
        assertTrue(player.shuffle)
        Queue.play(player, items, 1)
        assertTrue(player.shuffle)
        Queue.play(player, items, 0, shuffle = false)
        assertFalse(player.shuffle)
    }

    @Test fun theToggleRestartsARestoredQueueAndPausesAPlayingOne() {
        val player = TestPlayer()
        player.setMediaItems(TestPlayer().apply { load("a", "b") }.items)
        assertEquals(Player.STATE_IDLE, player.playbackState)
        Queue.togglePlay(player)
        assertTrue(player.prepared && player.playing)
        assertTrue(Queue.isOn(player))
        Queue.togglePlay(player)
        assertFalse(player.playing)
    }

    @Test fun theQueueIsListedInPlayOrder() {
        val player = TestPlayer().apply { load("a", "b", "c") }
        assertEquals(listOf(0, 1, 2), Queue.inPlayOrder(player))
        assertEquals("b", Queue.title(player.getMediaItemAt(1), null))
    }
}
