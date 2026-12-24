package io.github.andreygladkov.inkgallery.video

import org.robolectric.shadows.ShadowMediaPlayer
import android.media.MediaPlayer
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.TextureView
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkgallery.A9
import io.github.andreygladkov.inkgallery.FakeMedia
import io.github.andreygladkov.inkgallery.FakeMedia.Row
import io.github.andreygladkov.inkgallery.allowManagingMedia
import io.github.andreygladkov.inkgallery.drainBackground
import io.github.andreygladkov.inkgallery.media.Item
import io.github.andreygladkov.inkgallery.registerVideo
import io.github.andreygladkov.inkgallery.viewer.ViewerActivity
import androidx.core.content.IntentCompat
import androidx.core.view.isVisible
import io.github.andreygladkov.inkgallery.deliverResult
import io.github.andreygladkov.inkgallery.viewer.Actions
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class VideoActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val clip = Item(FakeMedia.videoUri(7), "clip.mp4", isVideo = true, isInLibrary = true, albumId = "camera", durationMs = 90_000)

    @Before fun library() {
        FakeMedia.install()
        allowManagingMedia(context, false)
        FakeMedia.add(context, Row(7, "clip.mp4", "camera", "Camera", takenAt = 2_000, durationMs = 90_000))
        FakeMedia.add(context, Row(1, "photo.png", "camera", "Camera", takenAt = 1_000))
        registerVideo(context, clip.uri, 90_000)
    }

    @After fun settle() = drainBackground()

    private fun play(): ActivityController<VideoActivity> {
        val controller = Robolectric.buildActivity(VideoActivity::class.java, VideoActivity.intent(context, clip)).setup()
        idleUntil { controller.get().isPlaying }
        return controller
    }

    private fun Activity.button(label: String) = contentRoot(this).find<InkButton>().single { it.text.toString() == label }

    private fun Activity.time() = contentRoot(this).find<InkTextView>().first { it.tag == "ink_header_title" }.text.toString()

    private fun Activity.tapScreen() = contentRoot(this).find<TextureView>().single().performClick()

    private fun elapse(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun aVideoPlaysAtOnceWithTheControlsHiddenAndTheScreenKeptOn() {
        val activity = play().get()
        assertFalse(activity.button("Пауза").isShown)
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
    }

    @Test fun theControlsShowTheTimeAndMoveTheVideo() {
        val activity = play().get()
        activity.tapScreen()
        assertTrue(activity.button("Пауза").isShown)
        assertEquals("0:00 / 1:30", activity.time())
        elapse(3_000)
        assertEquals("0:03 / 1:30", activity.time())

        activity.button("+10 с").performClick()
        assertEquals("0:13 / 1:30", activity.time())
        elapse(0)
        assertEquals(13, activity.position / 1000)
        activity.button("−10 с").performClick()
        activity.button("−10 с").performClick()
        elapse(0)
        assertEquals(0, activity.position / 1000)

        activity.button("Пауза").performClick()
        assertFalse(activity.isPlaying)
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON == 0)
        activity.button("Играть").performClick()
        assertTrue(activity.isPlaying)

        activity.tapScreen()
        assertFalse(activity.button("Пауза").isShown)
    }

    @Test fun theEndLeavesTheLastFrameWithTheControlsAndPlaysAgainFromTheStart() {
        val activity = play().get()
        elapse(91_000)
        assertFalse(activity.isPlaying)
        assertTrue(activity.button("Играть").isShown)
        assertEquals("1:30 / 1:30", activity.time())
        activity.button("Играть").performClick()
        assertTrue(activity.isPlaying)
        assertTrue(activity.position < 1_000)
    }

    @Test fun leavingPausesAndComingBackPlaysOn() {
        val controller = play()
        elapse(5_000)
        controller.pause().stop()
        assertFalse(controller.get().isPlaying)
        elapse(5_000)
        controller.restart().resume()
        assertTrue(controller.get().isPlaying)
        assertEquals(5, controller.get().position / 1000)
    }

    @Test fun aVideoReadyOnlyAfterTheAppWasLeftWaitsForItsReturn() {
        val controller = Robolectric.buildActivity(VideoActivity::class.java, VideoActivity.intent(context, clip)).create().start().resume()
        controller.pause().stop()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(controller.get().isPlaying)
        assertTrue(controller.get().window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON == 0)
        controller.restart().resume()
        assertTrue(controller.get().isPlaying)
    }

    @Test fun pausedAndPlayedAgainItGoesOnFromThere() {
        val activity = play().get()
        elapse(4_000)
        activity.tapScreen()
        activity.button("Пауза").performClick()
        activity.button("Играть").performClick()
        assertEquals(4, activity.position / 1000)
    }

    @Test fun aVideoOfUnknownLengthShowsTheTimePlayedAndSkipsForward() {
        val endless = Item(FakeMedia.videoUri(9), "stream.mp4", isVideo = true)
        registerVideo(context, endless.uri, -1)
        val activity = Robolectric.buildActivity(VideoActivity::class.java, VideoActivity.intent(context, endless)).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        activity.tapScreen()
        activity.button("+10 с").performClick()
        assertEquals("0:10", activity.time())
        contentRoot(activity).find<ProgressLine>().single().apply {
            val time = android.os.SystemClock.uptimeMillis()
            dispatchTouchEvent(android.view.MotionEvent.obtain(time, time, android.view.MotionEvent.ACTION_UP, width / 2f, 1f, 0))
        }
        assertEquals("0:10", activity.time())
    }

    @Test fun aVideoOpenedFromTheGridPlaysInSpeedAndBackGivesTheUsualModeBack() {
        A9.installService(context)
        val video = play()
        assertEquals(listOf("TEMPORARY SPEED"), A9.modeChanges(context))
        video.pause().stop().destroy()
        assertEquals(listOf("TEMPORARY SPEED", "RESTORE"), A9.modeChanges(context))
    }

    @Test fun aVideoOpenedFromAPhotoGoesBackToClear() {
        A9.installService(context)
        val viewer = Robolectric.buildActivity(ViewerActivity::class.java, ViewerActivity.intent(context, clip, null)).setup()
        idleUntil { viewer.get().shownPhoto != null }
        val video = Robolectric.buildActivity(VideoActivity::class.java, VideoActivity.intent(context, clip)).create().start()
        viewer.pause().stop()
        video.resume()
        video.pause()
        viewer.restart().resume()
        video.stop().destroy()
        assertEquals(listOf("TEMPORARY CLEAR", "TEMPORARY SPEED", "TEMPORARY CLEAR"), A9.modeChanges(context))
        viewer.pause().stop()
        assertEquals(listOf("TEMPORARY CLEAR", "TEMPORARY SPEED", "TEMPORARY CLEAR", "RESTORE"), A9.modeChanges(context))
    }

    private fun Activity.action(label: String) = contentRoot(this).find<InkButton>().first { it.text.toString() == label }

    @Test fun theVideoCanBeSharedLookedIntoAndDeletedFromThePlayer() {
        val activity = play().get()
        drainBackground()
        activity.tapScreen()
        assertTrue(activity.action("Удалить").isShown, "the actions are not at the bottom with the playback")
        activity.action("Поделиться").performClick()
        val chooser = assertNotNull(shadowOf(activity).nextStartedActivity)
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(clip.uri, IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, android.net.Uri::class.java))

        activity.action("Сведения").performClick()
        assertEquals(io.github.andreygladkov.inkgallery.viewer.InfoActivity::class.java.name, shadowOf(activity).nextStartedActivity?.component?.className)

        activity.action("Удалить").performClick()
        assertEquals(listOf(clip.uri), FakeMedia.deleteRequests)
        activity.deliverResult(Actions.REQUEST_DELETE, Activity.RESULT_OK)
        assertTrue(activity.isFinishing)
        assertEquals(VideoActivity.RESULT_DELETED, shadowOf(activity).resultCode)
        assertEquals(clip.uri, shadowOf(activity).resultIntent.data)
    }

    @Test fun aVideoThatCannotBePlayedOffersOnlyItsNameAndActions() {
        org.robolectric.shadows.ShadowMediaPlayer.addException(org.robolectric.shadows.util.DataSource.toDataSource(context, clip.uri), java.io.IOException("broken"))
        val activity = Robolectric.buildActivity(VideoActivity::class.java, VideoActivity.intent(context, clip)).setup().get()
        drainBackground()
        activity.tapScreen()
        val shown = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }
        assertEquals(listOf("Это видео не воспроизвести", "clip.mp4", "Поделиться", "Сведения", "Удалить"), shown)
        assertFalse(contentRoot(activity).find<ProgressLine>().single().isShown)
    }

    @Test fun aVideoFromOutsideTheLibraryCannotBeDeleted() {
        io.github.andreygladkov.inkgallery.FakeShared.install(context)
        io.github.andreygladkov.inkgallery.FakeShared.type = "video/mp4"
        registerVideo(context, io.github.andreygladkov.inkgallery.FakeShared.uri, 10_000)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(io.github.andreygladkov.inkgallery.FakeShared.uri, "video/mp4")
        val activity = Robolectric.buildActivity(VideoActivity::class.java, intent).setup().get()
        drainBackground()
        assertFalse(activity.action("Удалить").isVisible)
        assertTrue(activity.action("Поделиться").isVisible)
    }

    @Test fun aVideoAnotherAppOpensPlaysToo() {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(clip.uri, "video/mp4")
        val controller = Robolectric.buildActivity(VideoActivity::class.java, intent).setup()
        idleUntil { controller.get().isPlaying }
    }

    @Test fun anUnplayableVideoSaysSo() {
        val broken = Item(FakeMedia.videoUri(99), "broken.mp4", isVideo = true)
        val activity = Robolectric.buildActivity(VideoActivity::class.java, VideoActivity.intent(context, broken)).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Это видео не воспроизвести" })
    }

    @Test fun aVideoThatFailsPartWayKeepsItsNameAndLetsTheScreenGoOff() {
        lateinit var player: ShadowMediaPlayer
        ShadowMediaPlayer.setCreateListener { _, shadow -> player = shadow }
        val activity = play().get()
        activity.tapScreen()
        elapse(2_000)
        player.invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, 0)
        assertEquals("clip.mp4", activity.time())
        assertTheMessageHidesTheFrozenFrame(activity)
        elapse(3_000)
        activity.tapScreen()
        activity.tapScreen()
        assertEquals("clip.mp4", activity.time())
        assertFalse(activity.isPlaying)
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON == 0)
    }

    private fun assertTheMessageHidesTheFrozenFrame(activity: Activity) {
        val root = contentRoot(activity)
        render(root)
        val frame = root.find<TextureView>().single()
        val message = root.find<InkTextView>().single { it.text.toString() == "Это видео не воспроизвести" }
        assertEquals(frame.width to frame.height, message.width to message.height)
        assertEquals(InkStyle.of(activity).background, (message.background as ColorDrawable).color)
        assertFalse(message.isClickable)
    }
}
