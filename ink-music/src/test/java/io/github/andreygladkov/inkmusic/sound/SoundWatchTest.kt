package io.github.andreygladkov.inkmusic.sound

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkmusic.TestPlayer
import io.github.andreygladkov.inkmusic.books.Book
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class SoundWatchTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val player = TestPlayer()
    private val output = RecordingOutput()
    private val rock = Sound(isOn = true, preset = 9, bass = 2)

    @Test fun attachesToTheSessionAndPlaysUnchangedWhileOff() {
        player.load("a")
        SoundWatch(context, player, output).start(7)
        assertEquals(listOf("attach 7", "play null"), output.calls)
    }

    @Test fun musicPlaysWithTheSoundAsItChanges() {
        player.load("a")
        SoundWatch(context, player, output).start(7)
        Sound.save(context, rock)
        Sound.save(context, rock.copy(bass = 0))
        assertEquals(listOf("attach 7", "play null", "play $rock", "play ${rock.copy(bass = 0)}"), output.calls)
    }

    @Test fun aBookPlaysUnchangedAndTheMusicAfterItGetsTheSoundBack() {
        Sound.save(context, rock)
        player.load("Глава 1", ids = listOf(Book.chapterId("Дюна", "Дюна/1.mp3")))
        val watch = SoundWatch(context, player, output).apply { start(7) }
        player.load("a")
        idle()
        watch.stop()
        assertEquals(listOf("attach 7", "play null", "play $rock", "release"), output.calls)
    }

    @Test fun anotherTrackOfMusicKeepsTheSoundWithoutTuningAgain() {
        Sound.save(context, rock)
        player.load("a")
        val watch = SoundWatch(context, player, output).apply { start(7) }
        player.load("b")
        idle()
        assertEquals(listOf("attach 7", "play $rock"), output.calls)
        watch.stop()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private class RecordingOutput : SoundOutput {
        val calls = mutableListOf<String>()

        override fun attach(sessionId: Int) {
            calls += "attach $sessionId"
        }

        override fun play(sound: Sound?) {
            calls += "play $sound"
        }

        override fun release() {
            calls += "release"
        }
    }
}
