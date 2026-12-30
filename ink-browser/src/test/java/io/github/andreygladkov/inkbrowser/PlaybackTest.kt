package io.github.andreygladkov.inkbrowser

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkbrowser.playback.Playback
import io.github.andreygladkov.inkbrowser.playback.PlaybackService
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.util.ReflectionHelpers
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PlaybackTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val told = mutableListOf<String>()

    private inner class Page(private val playback: Playback) : Playback.Source {
        override val title = "Лекция"
        override val site = "example.com"

        override fun play() {
            told += "play"
            playback.follow(this) { false }
        }

        override fun pause() {
            told += "pause"
            playback.follow(null) { false }
        }
    }

    private fun tellFocus(change: Int, context: Context = app) = shadowOf(context.getSystemService(AudioManager::class.java)).lastAudioFocusRequest.audioFocusRequest.let { request ->
        val listener = ReflectionHelpers.callInstanceMethod<AudioManager.OnAudioFocusChangeListener>(request, "getOnAudioFocusChangeListener")
        listener.onAudioFocusChange(change)
    }

    @Test
    fun `a call only interrupts and another player stops for good`() {
        val playback = Playback(app)
        playback.follow(Page(playback)) { false }
        tellFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(playback.isPlaying)
        tellFocus(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(playback.isPlaying)
        tellFocus(AudioManager.AUDIOFOCUS_LOSS)
        tellFocus(AudioManager.AUDIOFOCUS_GAIN)
        assertEquals(listOf("pause", "play", "pause"), told)
    }

    @Test
    fun `what the reader paused during a call stays paused after it`() {
        val playback = Playback(app)
        playback.follow(Page(playback)) { false }
        tellFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        playback.pause()
        tellFocus(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(playback.isPlaying)
    }

    @Test
    fun `pulling the headphones out pauses, and a paused page is not told of them`() {
        val playback = Playback(app)
        playback.follow(Page(playback)) { false }
        repeat(2) {
            app.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(listOf("pause"), told)
    }

    @Test
    fun `a closed page is let go of`() {
        val playback = Playback(app)
        playback.follow(Page(playback)) { false }
        playback.follow(null) { true }
        assertNull(playback.source)
    }

    @Test
    fun `the lock screen pauses, plays again and closes`() {
        val playback = Browser.of(app).playback
        playback.follow(Page(playback)) { false }
        val service = Robolectric.buildService(PlaybackService::class.java).create().startCommand(0, 0)
        val shadow = shadowOf(service.get())
        fun labels() = shadow.lastForegroundNotification.let { shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(shadow.lastForegroundNotificationId) ?: it }.actions.map { it.title.toString() }
        assertEquals(listOf("Pause", "Stop"), labels())
        service.get().onStartCommand(Intent("pause"), 0, 1)
        assertEquals(listOf("Play", "Stop"), labels())
        service.get().onStartCommand(Intent("play"), 0, 2)
        assertTrue(playback.isPlaying && !shadow.isStoppedBySelf)
        service.get().onStartCommand(Intent("close"), 0, 3)
        assertTrue(!playback.isPlaying && shadow.isStoppedBySelf)
        service.destroy()
        playback.follow(null) { true }
    }

    @Test
    fun `a call of any length does not take the controls away`() {
        val playback = Browser.of(app).playback
        playback.follow(Page(playback)) { false }
        val service = Robolectric.buildService(PlaybackService::class.java).create().startCommand(0, 0)
        tellFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, Browser.of(app).context)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(30))
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        tellFocus(AudioManager.AUDIOFOCUS_GAIN, Browser.of(app).context)
        assertTrue(playback.isPlaying)
        service.destroy()
        playback.follow(null) { true }
    }

    @Test
    fun `the phone stays awake a while for what comes next`() {
        val playback = Playback(app)
        playback.follow(Page(playback)) { false }
        val lock = ShadowPowerManager.getLatestWakeLock()
        playback.follow(null) { false }
        assertTrue(lock.isHeld)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(2))
        assertFalse(lock.isHeld)
    }

    @Test
    fun `the phone may sleep at once after the reader's own pause`() {
        val playback = Playback(app)
        playback.follow(Page(playback)) { false }
        val lock = ShadowPowerManager.getLatestWakeLock()
        assertTrue(lock.isHeld)
        playback.pause()
        assertFalse(lock.isHeld)
    }

    @Test
    fun `a paused page keeps the app running for ten minutes only`() {
        val playback = Browser.of(app).playback
        val page = Page(playback)
        playback.follow(page) { false }
        val service = Robolectric.buildService(PlaybackService::class.java).create().startCommand(0, 0)
        page.pause()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(9))
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(2))
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
        playback.follow(null) { true }
    }
}
