package io.github.andreygladkov.inkmusic.play

import android.app.Activity
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.inkmusic.TestPlayer
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class QueueActivityTest {
    private val player = TestPlayer()

    @Before fun connect() = TestPlayer.connect(player)

    @After fun disconnect() = TestPlayer.disconnect()

    @Test fun listsTheQueueWithThePlayingTrackMarked() {
        player.load("Один", "Два", "Три", at = 1)
        val activity = Robolectric.buildActivity(QueueActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals(listOf("Один", "Два", "Три"), rows(activity).map { it.text.toString() })
        assertEquals(listOf("Два"), rows(activity).filter { it.isSelected }.map { it.text.toString() })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun aTapPlaysThatTrackAndCloses() {
        player.load("Один", "Два", "Три")
        val activity = Robolectric.buildActivity(QueueActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        rows(activity).first { it.text.toString() == "Три" }.performClick()
        assertEquals(2, player.index)
        assertTrue(player.playing)
        assertTrue(activity.isFinishing)
    }

    @Test fun theArrowReturnsToThePlayerWithoutChangingTheTrack() {
        player.load("Один", "Два", at = 1)
        val activity = Robolectric.buildActivity(QueueActivity::class.java).setup().get()
        contentRoot(activity).find<InkButton>().single { it.contentDescription == "Назад" }.performClick()
        assertTrue(activity.isFinishing)
        assertEquals(1, player.index)
    }

    private fun rows(activity: Activity) = contentRoot(activity).find<InkButton>().filter { it.isShown && !it.isBordered && !it.text.isNullOrEmpty() }
}
