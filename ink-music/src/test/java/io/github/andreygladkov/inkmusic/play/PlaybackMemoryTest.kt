package io.github.andreygladkov.inkmusic.play

import android.app.Application
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkmusic.TestPlayer
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PlaybackMemoryTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun aSavedQueueComesBackWhereItStoodWithoutPlaying() {
        val memory = PlaybackMemory(context)
        assertNull(memory.restore())
        val before = TestPlayer().apply { load("One", "Two", "Three", at = 1, artist = "Шишкин", artwork = "content://test/cover") }
        before.positionMs = 61_000
        before.shuffleModeEnabled = true
        before.repeatMode = Player.REPEAT_MODE_ONE
        memory.save(before)

        val after = TestPlayer()
        memory.restore()!!.applyTo(after)
        assertEquals(before.items.map { it.mediaId }, after.items.map { it.mediaId })
        assertEquals(before.items.map { it.localConfiguration?.uri }, after.items.map { it.requestMetadata.mediaUri })
        assertEquals("Two", Queue.title(after.currentMediaItem, null))
        assertEquals("Шишкин", after.currentMediaItem?.mediaMetadata?.artist)
        assertEquals("content://test/cover", after.currentMediaItem?.mediaMetadata?.artworkUri.toString())
        assertEquals(61_000, after.currentPosition)
        assertTrue(after.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_ONE, after.repeatMode)
        assertFalse(after.playing)
        assertEquals(Player.STATE_IDLE, after.playbackState)
    }
}
