package io.github.andreygladkov.inkmusic.play

import androidx.media3.common.MediaMetadata
import io.github.andreygladkov.inkmusic.TestPlayer
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class QueueNamesPlayerTest {
    @Test fun theQueueNamesTheTrackAndTheFileGivesOnlyItsPicture() {
        val player = TestPlayer()
        player.load("Два друга", artist = "Король и Шут")
        val picture = byteArrayOf(1, 2, 3)
        player.tags[0] = MediaMetadata.Builder().setTitle("Два Друга").setArtist("Король И Шут [drivemusic.me]").setAlbumTitle("drivemusic.me")
            .setArtworkData(picture, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()
        player.update()

        val shown = QueueNamesPlayer(player).mediaMetadata
        assertEquals("Два друга", shown.displayTitle)
        assertEquals("Король и Шут", shown.artist)
        assertNull(shown.albumTitle)
        assertContentEquals(picture, shown.artworkData)
    }

    @Test fun whereTheQueueHasNoNamesTheFilesAreCleaned() {
        val player = TestPlayer()
        player.load("korol-i-shut-dva-druga")
        player.tags[0] = MediaMetadata.Builder().setTitle("Два Друга").setArtist("Король И Шут [drivemusic.me]").setAlbumTitle("drivemusic.me").build()
        player.update()

        val shown = QueueNamesPlayer(player).mediaMetadata
        assertEquals("Два Друга", shown.title)
        assertEquals("Король И Шут", shown.artist)
        assertNull(shown.albumTitle)
    }

    @Test fun anEmptyQueueHasNothingToName() {
        assertEquals(MediaMetadata.EMPTY, QueueNamesPlayer(TestPlayer()).mediaMetadata)
    }
}
