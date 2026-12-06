package io.github.andreygladkov.inkmusic.books

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkmusic.TestPlayer
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.Tags
import io.github.andreygladkov.inkmusic.library.Track
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class BookPlacesTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val places = BookPlaces(context)
    private val book = Book.all(Library("Books", listOf("Дюна"), listOf(Track("Дюна/1.mp3", "a"), Track("Дюна/2.mp3", "b"), Track("Дюна/3.mp3", "c")))).single()

    @Test fun aPlayingBookKeepsItsChapterPositionAndSpeedButMusicIsNotKept() {
        val player = TestPlayer()
        player.load("1", "2", "3", at = 1, ids = book.chapters.map { Book.chapterId(book.path, it.path) })
        player.positionMs = 61_000
        player.setPlaybackSpeed(1.5f)
        places.save(player)
        assertEquals(BookPlaces.Place("Дюна/2.mp3", 61_000, 1.5f, isFinished = false), places.of("Дюна"))

        player.load("song")
        places.save(player)
        assertNull(places.of("song"))
        assertEquals("Дюна/2.mp3", places.of("Дюна")?.chapter)
    }

    @Test fun aBookPlayedToItsEndIsFinishedAndKeepsItsSpeed() {
        val player = TestPlayer()
        player.load("1", "2", "3", at = 2, ids = book.chapters.map { Book.chapterId(book.path, it.path) })
        player.setPlaybackSpeed(1.25f)
        player.positionMs = 200_000
        player.ended = true
        player.update()
        places.save(player)
        assertEquals(BookPlaces.Place("Дюна/3.mp3", 0, 1.25f, isFinished = true), places.of("Дюна"))
        assertEquals(BookPlaces.Status.Finished, places.status(book, emptyMap()))
    }

    @Test fun theStatusCountsChaptersAndThePercentOnceEveryLengthIsKnown() {
        assertEquals(BookPlaces.Status.New, places.status(book, emptyMap()))
        val player = TestPlayer()
        player.load("1", "2", "3", at = 1, ids = book.chapters.map { Book.chapterId(book.path, it.path) })
        player.positionMs = 50_000
        places.save(player)
        assertEquals(BookPlaces.Status.Listening(2, 3, null), places.status(book, emptyMap()))
        val tags = book.chapters.associate { it.path to Tags(durationMs = 100_000) }
        assertEquals(BookPlaces.Status.Listening(2, 3, 50), places.status(book, tags))
    }

    @Test fun theBookLeftForAnotherQueueIsKeptWhereItWas() {
        val player = TestPlayer()
        player.load("1", "2", "3", at = 2, ids = book.chapters.map { Book.chapterId(book.path, it.path) })
        player.positionMs = 33_000
        val left = Player.PositionInfo(null, 2, player.currentMediaItem, null, 2, 33_000, 33_000, C.INDEX_UNSET, C.INDEX_UNSET)
        places.saveLeft(left, 1.75f)
        assertEquals(BookPlaces.Place("Дюна/3.mp3", 33_000, 1.75f, isFinished = false), places.of("Дюна"))
    }

    @Test fun aFinishedBookStaysFinishedWhenAnotherQueueReplacesIt() {
        val player = TestPlayer()
        player.load("1", "2", "3", at = 2, ids = book.chapters.map { Book.chapterId(book.path, it.path) })
        player.positionMs = 200_000
        player.ended = true
        player.update()
        places.save(player)
        val left = Player.PositionInfo(null, 2, player.currentMediaItem, null, 2, 200_000, 200_000, C.INDEX_UNSET, C.INDEX_UNSET)
        places.saveLeft(left, 1f)
        assertEquals(BookPlaces.Status.Finished, places.status(book, emptyMap()))
    }

    @Test fun aChapterGoneFromTheFolderStartsTheBookAnew() {
        val player = TestPlayer()
        player.load("old", ids = listOf(Book.chapterId("Дюна", "Дюна/old.mp3")))
        places.save(player)
        assertEquals(BookPlaces.Status.New, places.status(book, emptyMap()))
    }
}
