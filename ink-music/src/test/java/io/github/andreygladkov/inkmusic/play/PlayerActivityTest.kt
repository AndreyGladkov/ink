package io.github.andreygladkov.inkmusic.play

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.widget.ImageView
import androidx.core.graphics.createBitmap
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmusic.TestPlayer
import java.io.ByteArrayOutputStream
import java.time.Duration
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class PlayerActivityTest {
    private val player = TestPlayer()

    @Before fun connect() = TestPlayer.connect(player)

    @After fun disconnect() = TestPlayer.disconnect()

    @Test fun showsTheTrackItsArtistAndAlbumAndWhereItIs() {
        player.load("Утро", "Вечер")
        player.tags[0] = MediaMetadata.Builder().setTitle("Утро в сосновом лесу").setArtist("Шишкин").setAlbumTitle("Лес").build()
        player.positionMs = 83_000
        player.update()
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "Утро в сосновом лесу" in texts(activity) }
        assertTrue("Шишкин · Лес" in texts(activity))
        assertTrue("1:23 / 3:20" in texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        player.positionMs = 95_000
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("1:23 / 3:20" in texts(activity))
        contentRoot(activity).find<InkTextView>().first { it.text.toString() == "1:23 / 3:20" }.performClick()
        assertTrue("1:35 / 3:20" in texts(activity))
    }

    @Test fun theButtonsPlayPauseAndSkip() {
        player.load("a", "b", "c", at = 1)
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "b" in texts(activity) }

        described(activity, "Играть").performClick()
        assertTrue(player.playing)
        idleUntil { contentRoot(activity).find<InkButton>().any { it.contentDescription == "Пауза" } }
        described(activity, "Пауза").performClick()
        assertFalse(player.playing)

        described(activity, "Следующий").performClick()
        idleUntil { "c" in texts(activity) }
        described(activity, "Предыдущий").performClick()
        idleUntil { "b" in texts(activity) }
    }

    @Test fun shuffleAndRepeatAreToggledAndNamed() {
        player.load("a", "b")
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "a" in texts(activity) }

        labelled(activity, "Перемешать").performClick()
        assertTrue(player.shuffle)
        idleUntil { labelled(activity, "Перемешать").isSelected }

        labelled(activity, "Повтор: нет").performClick()
        assertEquals(Player.REPEAT_MODE_ALL, player.repeat)
        idleUntil { contentRoot(activity).find<InkButton>().any { it.text.toString() == "Повтор: все" } }
        labelled(activity, "Повтор: все").performClick()
        assertEquals(Player.REPEAT_MODE_ONE, player.repeat)
        idleUntil { contentRoot(activity).find<InkButton>().any { it.text.toString() == "Повтор: один" } }
        assertPureBlackAndWhite(render(contentRoot(activity)))
        labelled(activity, "Повтор: один").performClick()
        assertEquals(Player.REPEAT_MODE_OFF, player.repeat)
    }

    @Test fun theQueueButtonOpensTheQueue() {
        player.load("a")
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        described(activity, "Очередь").performClick()
        assertEquals(QueueActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun withAnEmptyQueueNothingPlays() {
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "Ничего не играет" in texts(activity) }
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Играть" })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun aTrackThatCannotBePlayedIsNamed() {
        player.load("Битый")
        player.error = PlaybackException("bad", null, PlaybackException.ERROR_CODE_DECODING_FAILED)
        player.update()
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "«Битый» не воспроизводится" in texts(activity) }
    }

    @Test fun whilePlayingTheTimeAndTheBarMoveEachSecondAndStopOnPause() {
        player.load("a")
        player.positionMs = 10_000
        player.play()
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "0:10 / 3:20" in texts(activity) }
        val bar = contentRoot(activity).find<ProgressLine>().single()
        assertEquals(0.05f, bar.fraction, 0.001f)

        player.positionMs = 11_000
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertTrue("0:11 / 3:20" in texts(activity))
        assertEquals(0.055f, bar.fraction, 0.001f)
        assertPureBlackAndWhite(render(contentRoot(activity)))

        described(activity, "Пауза").performClick()
        idleUntil { contentRoot(activity).find<InkButton>().any { it.contentDescription == "Играть" } }
        player.positionMs = 15_000
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        assertTrue("0:11 / 3:20" in texts(activity))
    }

    @Test fun anEmbeddedPictureIsShownInBlackAndWhite() {
        val picture = createBitmap(300, 200).apply { eraseColor(Color.rgb(120, 160, 200)) }
        val png = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        player.load("a")
        player.tags[0] = MediaMetadata.Builder().setArtworkData(png, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()
        player.update()
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        val cover = contentRoot(activity).find<ImageView>().single()
        idleUntil { cover.isShown && cover.drawable != null }
        val shown = (cover.drawable as BitmapDrawable).bitmap
        val side = (160 * activity.resources.displayMetrics.density).roundToInt()
        assertEquals(side, shown.width)
        assertTrue(abs(side * 2 / 3 - shown.height) <= 1)
        assertPureBlackAndWhite(shown)

        player.tags.clear()
        player.load("b")
        idleUntil { !cover.isShown }
    }

    private fun texts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun described(activity: Activity, description: String) =
        contentRoot(activity).find<InkButton>().first { it.contentDescription == description }

    private fun labelled(activity: Activity, label: String) = contentRoot(activity).find<InkButton>().first { it.text.toString() == label }
}
