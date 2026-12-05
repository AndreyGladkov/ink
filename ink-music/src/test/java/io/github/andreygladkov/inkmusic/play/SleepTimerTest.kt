package io.github.andreygladkov.inkmusic.play

import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkmusic.TestPlayer
import io.github.andreygladkov.inkmusic.books.Book
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SleepTimerTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val chapters = (1..3).map { Book.chapterId("Дюна", "Дюна/$it.mp3") }
    private val player = TestPlayer().apply {
        load("1", "2", "3", ids = chapters)
        play()
    }
    private val watch = SleepTimer.Watch(context, player)

    @After fun stop() = watch.stop()

    @Test fun theChoiceGoesThroughTheMinutesAndTheChapterEndBackToOff() {
        assertEquals(SleepTimer.Choice.Off, SleepTimer.current(context))
        val minutes = listOf(15, 30, 45, 60).map {
            SleepTimer.next(context)
            assertIs<SleepTimer.Choice.Minutes>(SleepTimer.current(context)).minutes
        }
        assertEquals(listOf(15, 30, 45, 60), minutes)
        SleepTimer.next(context)
        assertEquals(SleepTimer.Choice.ChapterEnd, SleepTimer.current(context))
        SleepTimer.next(context)
        assertEquals(SleepTimer.Choice.Off, SleepTimer.current(context))
    }

    @Test fun theMinutesLeftAreCountedUp() {
        SleepTimer.next(context)
        val choice = assertIs<SleepTimer.Choice.Minutes>(SleepTimer.current(context))
        assertEquals(15, SleepTimer.minutesLeft(choice))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61))
        assertEquals(14, SleepTimer.minutesLeft(choice))
    }

    @Test fun aTimerFromBeforeARebootIsOff() {
        SleepTimer.next(context)
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        assertEquals(SleepTimer.Choice.Off, SleepTimer.current(context))
        repeat(5) { SleepTimer.next(context) }
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 8)
        assertEquals(SleepTimer.Choice.Off, SleepTimer.current(context))
    }

    @Test fun theTimerPausesWhenItRunsOutAndTurnsItselfOff() {
        watch.start()
        SleepTimer.next(context)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(14))
        assertTrue(player.playing)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1))
        assertFalse(player.playing)
        assertEquals(SleepTimer.Choice.Off, SleepTimer.current(context))
    }

    @Test fun aTimerSetBeforeTheServiceStartedStillFires() {
        SleepTimer.next(context)
        watch.start()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(15))
        assertFalse(player.playing)
    }

    @Test fun turningTheTimerOffKeepsPlaying() {
        watch.start()
        SleepTimer.next(context)
        repeat(5) { SleepTimer.next(context) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(20))
        assertTrue(player.playing)
    }

    @Test fun atTheChapterEndItStopsAtTheStartOfTheNextChapter() {
        watch.start()
        repeat(5) { SleepTimer.next(context) }
        player.positionMs = 199_000
        player.advance()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(player.playing)
        assertEquals(1, player.index)
        assertEquals(0, player.currentPosition)
        assertEquals(SleepTimer.Choice.Off, SleepTimer.current(context))
    }

    @Test fun theTimerGoesOffWhenTheBookEnds() {
        watch.start()
        repeat(5) { SleepTimer.next(context) }
        player.ended = true
        player.update()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SleepTimer.Choice.Off, SleepTimer.current(context))
    }

    @Test fun theTimerGoesOffWhenMusicTakesOverTheQueue() {
        watch.start()
        repeat(5) { SleepTimer.next(context) }
        player.setMediaItems(TestPlayer().apply { load("song", "next") }.items)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SleepTimer.Choice.Off, SleepTimer.current(context))
        player.advance()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(player.playing)
    }

    @Test fun skippingToTheNextChapterByHandIsNotItsEnd() {
        watch.start()
        repeat(5) { SleepTimer.next(context) }
        player.seekToNext()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(player.playing)
        assertEquals(SleepTimer.Choice.ChapterEnd, SleepTimer.current(context))
    }
}
