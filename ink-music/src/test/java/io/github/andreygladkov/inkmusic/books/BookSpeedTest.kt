package io.github.andreygladkov.inkmusic.books

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkmusic.TestPlayer
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class BookSpeedTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val places = BookPlaces(context)
    private val speed = BookSpeed(places)
    private val player = TestPlayer()
    private val dune = listOf("Дюна/1.mp3", "Дюна/2.mp3").map { Book.chapterId("Дюна", it) }

    @Test fun aBookPlaysAtTheSpeedItWasLeftAtAndMusicAtNormalSpeed() {
        player.load("1", "2", ids = dune)
        player.setPlaybackSpeed(1.5f)
        places.save(player)

        player.load("song")
        speed.follow(player)
        assertEquals(1f, player.speed)

        player.load("1", "2", at = 1, ids = dune)
        speed.follow(player)
        assertEquals(1.5f, player.speed)
    }

    @Test fun aSpeedChosenWhileTheBookPlaysIsLeftAlone() {
        player.load("1", "2", ids = dune)
        speed.follow(player)
        assertEquals(1f, player.speed)
        player.setPlaybackSpeed(1.75f)
        player.seekToNext()
        speed.follow(player)
        assertEquals(1.75f, player.speed)
    }

    @Test fun aNewBookStartsAtNormalSpeed() {
        player.load("song")
        player.setPlaybackSpeed(2f)
        player.load("1", "2", ids = dune)
        speed.follow(player)
        assertEquals(1f, player.speed)
    }
}
