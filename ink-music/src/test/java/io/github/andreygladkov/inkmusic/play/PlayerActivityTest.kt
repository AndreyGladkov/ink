package io.github.andreygladkov.inkmusic.play

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.view.MotionEvent
import android.widget.ImageView
import androidx.core.graphics.createBitmap
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.menuButton
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.openMenu
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.windowLeft
import io.github.andreygladkov.inkmusic.MainActivity
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.TestPlayer
import io.github.andreygladkov.inkmusic.books.Book
import io.github.andreygladkov.inkmusic.sound.EqualizerActivity
import io.github.andreygladkov.inkmusic.sound.Sound
import java.io.ByteArrayOutputStream
import java.time.Duration
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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

        assertEquals(listOf(R.drawable.ic_skip_previous, R.drawable.ic_play, R.drawable.ic_skip_next),
            contentRoot(activity).find<InkButton>().filter { it.isShown && it.iconSizeDp > 30f }.map { it.icon })
        val root = contentRoot(activity)
        val row = listOf("Назад", "Очередь", "Действия").map { root.menuButton(it).windowLeft() }
        assertEquals(row.sorted(), row)
        assertTrue(row[0] < root.width / 4 && row[1] > root.width / 2, "$row")
        root.menuItem("Перемешать").performClick()
        assertTrue(player.shuffle)
        idleUntil { root.menuItem("Перемешать").isSelected }

        root.menuItem("Повтор: нет").performClick()
        assertEquals(Player.REPEAT_MODE_ALL, player.repeat)
        idleUntil { root.openMenu().any { it.text.toString() == "Повтор: все" && it.isSelected } }
        root.menuItem("Повтор: все").performClick()
        assertEquals(Player.REPEAT_MODE_ONE, player.repeat)
        idleUntil { root.openMenu().any { it.text.toString() == "Повтор: один" && it.icon == R.drawable.ic_repeat_one } }
        assertPureBlackAndWhite(render(root))
        root.menuItem("Повтор: один").performClick()
        assertEquals(Player.REPEAT_MODE_OFF, player.repeat)
    }

    @Test fun aTapOnTheBarSeeksToThatPlace() {
        player.load("a")
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "0:00 / 3:20" in texts(activity) }
        val bar = contentRoot(activity).find<ProgressLine>().single()
        val x = bar.paddingLeft + (bar.width - bar.paddingLeft - bar.paddingRight) / 4f
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            bar.dispatchTouchEvent(MotionEvent.obtain(0, 0, action, x, bar.height / 2f, 0))
        }
        assertEquals(50_000, player.positionMs)
        idleUntil { "0:50 / 3:20" in texts(activity) }
    }

    @Test fun aFingerSlidingOverTheBarDoesNotSeek() {
        player.load("a")
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "0:00 / 3:20" in texts(activity) }
        val bar = contentRoot(activity).find<ProgressLine>().single()
        bar.dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, bar.paddingLeft.toFloat(), bar.height / 2f, 0))
        bar.dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, bar.width - bar.paddingRight.toFloat(), bar.height / 2f, 0))
        assertEquals(0, player.positionMs)
    }

    @Test fun theQueueButtonOpensTheQueue() {
        player.load("a")
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        described(activity, "Очередь").performClick()
        assertEquals(QueueActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun theArrowGoesBackToTheScreenThePlayerWasOpenedFrom() {
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        shadowOf(activity).setIsTaskRoot(false)
        described(activity, "Назад").performClick()
        assertTrue(activity.isFinishing)
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test fun withNothingUnderThePlayerTheArrowOpensTheTabs() {
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        shadowOf(activity).setIsTaskRoot(true)
        described(activity, "Назад").performClick()
        assertTrue(activity.isFinishing)
        assertEquals(MainActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun theEqualizerButtonOpensTheEqualizerAndShowsWhetherItIsOn() {
        player.load("a")
        val screen = Robolectric.buildActivity(PlayerActivity::class.java).setup()
        val activity = screen.get()
        idleUntil { "a" in texts(activity) }
        val equalizer = contentRoot(activity).menuItem("Эквалайзер")
        assertEquals(R.drawable.ic_equalizer, equalizer.icon)
        assertFalse(equalizer.isSelected)
        equalizer.performClick()
        assertEquals(EqualizerActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)

        screen.pause().stop()
        Sound.save(ApplicationProvider.getApplicationContext(), Sound(isOn = true))
        screen.restart().start().resume()
        idleUntil { contentRoot(activity).menuItem("Эквалайзер").isSelected }
    }

    @Test fun withAnEmptyQueueNothingPlays() {
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "Ничего не играет" in texts(activity) }
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Играть" })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun untilThePlayerAnswersOnlyTheNavigationIsShown() {
        player.load("a")
        val answer = TestPlayer.connectLater(player)
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        val root = contentRoot(activity)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("Назад", "Очередь"), root.find<InkButton>().filter { it.isShown }.map { it.contentDescription })
        assertFalse(root.find<ProgressLine>().single().isShown)
        assertEquals(emptyList(), texts(activity).filter { it.isNotEmpty() })

        answer()
        idleUntil { "a" in texts(activity) }
        assertEquals(1, root.find<InkButton>().count { it.isShown && it.contentDescription == "Играть" })
        assertTrue(root.find<ProgressLine>().single().isShown)
    }

    @Test fun aQueueBroughtBackAfterARestartIsPreparedButNotPlayed() {
        player.load("Утро")
        player.prepared = false
        player.update()
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "Утро" in texts(activity) }
        assertTrue(player.prepared)
        assertFalse(player.playing)
    }

    @Test fun aTrackThatCannotBePlayedIsNamed() {
        player.load("Битый")
        player.prepared = false
        player.error = PlaybackException("bad", null, PlaybackException.ERROR_CODE_DECODING_FAILED)
        player.update()
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "«Битый» не воспроизводится" in texts(activity) }
        assertFalse(player.prepared)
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
        player.load("a")
        player.tags[0] = MediaMetadata.Builder().setArtworkData(picture(300, 200), MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()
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

    private fun picture(width: Int, height: Int): ByteArray {
        val picture = createBitmap(width, height).apply { eraseColor(Color.rgb(120, 160, 200)) }
        return ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun onASmallScreenTheCoverGivesWayToTheChapterAndTheTime() {
        assertNothingIsCut("Глава 1", "Александр Пушкин", "Капитанская дочка")
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun longNamesInTheLargestTextLeaveTheTimeOnASmallScreen() = assertLongNamesLeaveTheTime(SMALL_WIDTH, SMALL_HEIGHT)

    @Test fun longNamesInTheLargestTextLeaveTheTime() = assertLongNamesLeaveTheTime(824, 1648)

    private fun assertLongNamesLeaveTheTime(width: Int, height: Int) {
        ApplicationProvider.getApplicationContext<Application>().inkPrefs().edit()
            .putFloat(InkStyle.PREF_TEXT_SIZE_SP, InkStyle.TEXT_SIZES_SP.max()).putInt(InkStyle.PREF_WEIGHT, 700).commit()
        assertNothingIsCut("Концерт для фортепиано с оркестром № 1 си-бемоль минор, часть первая: Allegro non troppo e molto maestoso",
            "Государственный академический симфонический оркестр имени Е. Ф. Светланова",
            "Полное собрание симфоний, увертюр и концертов, том второй", width, height)
    }

    private fun assertNothingIsCut(title: String, artist: String, album: String, width: Int = SMALL_WIDTH, height: Int = SMALL_HEIGHT) {
        player.load(title, "Глава 2", ids = (1..2).map { Book.chapterId("Дюна", "Дюна/$it.mp3") })
        player.tags[0] = MediaMetadata.Builder().setArtist(artist).setAlbumTitle(album)
            .setArtworkData(picture(300, 300), MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()
        player.update()
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        val root = contentRoot(activity)
        val cover = root.find<ImageView>().single()
        idleUntil {
            render(root, width, height)
            cover.isShown && (cover.height == 0 || (cover.drawable as? BitmapDrawable)?.bitmap?.height == cover.height)
        }
        val density = activity.resources.displayMetrics.density
        assertTrue(cover.height == 0 || cover.height >= 40 * density - 1, "${cover.height}")
        val texts = root.find<InkTextView>().filter { it !is InkButton && it.isShown && it.text.isNotEmpty() }
        assertTrue(texts.any { it.text.toString() == "Глава 1 из 2" } && texts.any { " / " in it.text })
        texts.forEach { assertTrue(it.height >= it.paddingTop + it.layout.height + it.paddingBottom, "'${it.text}' is cut to ${it.height}") }
    }

    @Test fun aBookHasChapterJumpSpeedAndSleepControlsInPlaceOfShuffleAndRepeat() {
        player.load("Глава 1", "Глава 2", "Глава 3", at = 1, ids = (1..3).map { Book.chapterId("Дюна", "Дюна/$it.mp3") })
        player.positionMs = 20_000
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { "Глава 2 из 3" in texts(activity) }
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Действия" })
        assertTrue(described(activity, "Очередь").isShown)
        assertPureBlackAndWhite(render(contentRoot(activity)))

        described(activity, "Назад на 30 секунд").performClick()
        assertEquals(0, player.positionMs)
        described(activity, "Вперёд на 30 секунд").performClick()
        assertEquals(30_000, player.positionMs)
        player.positionMs = 190_000
        described(activity, "Вперёд на 30 секунд").performClick()
        assertEquals(200_000, player.positionMs)
        described(activity, "Следующая глава").performClick()
        idleUntil { "Глава 3 из 3" in texts(activity) }

        labelled(activity, "Скорость 1×").performClick()
        assertEquals(1.25f, player.speed)
        idleUntil { labelled(activity, "Скорость 1,25×").isSelected }

        labelled(activity, "Сон: выкл").performClick()
        assertEquals(15, (SleepTimer.current(activity) as SleepTimer.Choice.Minutes).minutes)
        assertTrue(labelled(activity, "Сон: 15 мин").isSelected)
        repeat(4) { contentRoot(activity).find<InkButton>().first { it.text.startsWith("Сон") }.performClick() }
        assertTrue(labelled(activity, "Сон: конец главы").isShown)
    }

    @Test fun theSleepTimerCountsDownWhileTheBookIsPausedToo() {
        player.load("Глава 1", ids = listOf(Book.chapterId("Дюна", "Дюна/1.mp3")))
        SleepTimer.next(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(PlayerActivity::class.java).setup().get()
        idleUntil { labelled(activity, "Сон: 15 мин").isShown }
        assertTrue(texts(activity).none { it.startsWith("Глава 1 из") })
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61))
        assertTrue(labelled(activity, "Сон: 14 мин").isShown)
    }

    @Test fun theSpeedGoesUpToTwiceAndBack() {
        assertEquals(listOf(1.25f, 1.5f, 1.75f, 2f, 1f, 1.5f), listOf(1f, 1.25f, 1.5f, 1.75f, 2f, 1.3f).map(PlayerActivity::nextSpeed))
    }

    private fun texts(activity: Activity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun described(activity: Activity, description: String) =
        contentRoot(activity).find<InkButton>().first { it.contentDescription == description }

    private fun labelled(activity: Activity, label: String) = contentRoot(activity).find<InkButton>().first { it.text.toString() == label }
}
