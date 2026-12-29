package io.github.andreygladkov.inkbrowser

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
class SharingTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Suppress("DEPRECATION")
    private fun sent(text: String, title: String?): Intent {
        Sharing.send(app, text, title)
        val chooser = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        return chooser.getParcelableExtra(Intent.EXTRA_INTENT)!!
    }

    @Test
    fun `a page is sent as its address with the title beside it`() {
        val sent = sent("https://example.com/a", "Пример")
        assertEquals("text/plain", sent.type)
        assertEquals("https://example.com/a" to "Пример", sent.getStringExtra(Intent.EXTRA_TEXT) to sent.getStringExtra(Intent.EXTRA_SUBJECT))
    }

    @Test
    fun `a site cannot share more than Android hands over`() = assertEquals(100_000, sent("x".repeat(2_000_000), null).getStringExtra(Intent.EXTRA_TEXT)!!.length)

    @Test
    fun `a page without a title is sent without a subject`() = assertFalse(sent("https://example.com/", "").hasExtra(Intent.EXTRA_SUBJECT))
}
