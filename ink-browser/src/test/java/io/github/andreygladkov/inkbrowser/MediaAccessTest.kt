package io.github.andreygladkov.inkbrowser

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.CAMERA
import android.Manifest.permission.RECORD_AUDIO
import android.app.Activity
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkbrowser.prompts.PagePrompts
import io.github.andreygladkov.inkbrowser.prompts.Question
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.MediaSource
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class MediaAccessTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val android = AndroidPermissions(app)
    private val media = MediaAccess(app, android)
    private val prompts = PagePrompts(app, { SITE }, { _, _ -> false }) {}
    private val permissions = PagePermissions(SiteLocation(app, android) { _, _ -> }, prompts, {}, { wanted, onAnswer -> media.ask(activity, wanted, onAnswer) }) {}
    private val told = mutableListOf<String>()

    private val camera = source(MediaSource.SOURCE_CAMERA)
    private val microphone = source(MediaSource.SOURCE_MICROPHONE)

    private fun source(kind: Int) = object : MediaSource() {}.also { ReflectionHelpers.setField(MediaSource::class.java, it, "source", kind) }

    private fun ask(video: MediaSource?, audio: MediaSource?) = permissions.onMediaPermissionRequest(GeckoSession(), SITE, video?.let { arrayOf(it) }, audio?.let { arrayOf(it) },
        object : PermissionDelegate.MediaCallback {
            override fun grant(video: MediaSource?, audio: MediaSource?) {
                told += "camera ${video != null}, microphone ${audio != null}"
            }

            override fun reject() {
                told += "refused"
            }
        })

    private fun question() = prompts.question as Question.Message

    @Test
    fun `a site gets only what it asked for once the reader agrees`() {
        ask(camera, null)
        assertEquals(app.getString(R.string.camera_ask), question().text)
        question().onConfirm(emptyList())
        ask(camera, microphone)
        assertEquals(app.getString(R.string.camera_and_microphone_ask), question().text)
        question().onConfirm(emptyList())
        ask(null, microphone)
        question().onCancel()
        assertEquals(listOf("camera true, microphone false", "camera true, microphone true", "refused"), told)
    }

    @Test
    fun `the screen is never shared and a page left behind gets nothing`() {
        ask(source(MediaSource.SOURCE_SCREEN), null)
        assertNull(prompts.question)
        ask(camera, null)
        prompts.onNewPage()
        assertEquals(listOf("refused", "refused"), told)
    }

    private fun askAndroid(vararg wanted: String) = permissions.onAndroidPermissionsRequest(GeckoSession(), arrayOf(*wanted), object : PermissionDelegate.Callback {
        override fun grant() {
            told += "granted ${wanted.size}"
        }

        override fun reject() {
            told += "rejected ${wanted.size}"
        }
    })

    @Test
    fun `Android is asked one thing at a time and each gets its own answer`() {
        askAndroid(CAMERA)
        askAndroid(CAMERA, RECORD_AUDIO)
        assertTrue(told.isEmpty())
        shadowOf(app).grantPermissions(CAMERA)
        android.onAnswered(activity)
        assertEquals(listOf("granted 1"), told)
        android.onAnswered(activity)
        assertEquals(listOf("granted 1", "rejected 2"), told)
        askAndroid(CAMERA)
        assertEquals("granted 1", told.last())
    }

    @Test
    fun `an answer that leads to another request asks Android for it once`() {
        val answers = mutableListOf<String>()
        android.request(activity, listOf(CAMERA)) {
            answers += "first"
            android.request(activity, listOf(RECORD_AUDIO)) { answers += "second" }
        }
        shadowOf(activity).clearNextStartedActivities()
        val rebuilt = Robolectric.buildActivity(Activity::class.java).setup().get()
        android.onAnswered(rebuilt)
        assertEquals(listOf("first"), answers)
        assertNotNull(shadowOf(rebuilt).nextStartedActivity)
        assertNull(shadowOf(activity).nextStartedActivity)
        android.onAnswered(activity)
        assertEquals(listOf("first", "second"), answers)
    }

    @Test
    fun `leave to use the camera is not taken for the location's`() {
        shadowOf(app).grantPermissions(CAMERA, RECORD_AUDIO)
        askAndroid(ACCESS_FINE_LOCATION)
        assertEquals(listOf("rejected 1"), told)
    }

    private companion object {
        const val SITE = "https://example.com"
    }
}
