package io.github.andreygladkov.inkbrowser

import android.app.Activity
import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.A9_HEIGHT
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.A9_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPageNumber
import io.github.andreygladkov.ink.ui.InkTextView
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.WebRequestError
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import io.github.andreygladkov.ink.R as InkR

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PageOpeningTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val tapped = mutableListOf<String>()
    private val row = PageRow(activity, View(activity), View(activity), { tapped += "settings" }, { tapped += "stop" }, {}) {}
    private val failure = FailureView(activity) { tapped += "retry" }

    init {
        activity.setContentView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            addView(FrameLayout(activity).apply { addView(failure) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(row)
        })
    }

    private fun LinearLayout.says(text: String) = find<InkTextView>().any { it.text.toString() == text }

    private fun stop() = row.find<InkButton>().first { it.contentDescription == activity.getString(R.string.stop) }

    @Test
    fun `a page on its way is named over the number of the one still shown and can be stopped`() {
        val shown = PagePosition(1, 8, true, false, false)
        row.show(shown, true, "figure.ai", null)
        assertTrue(row.says(activity.getString(R.string.opening, "figure.ai")))
        stop().performClick()
        assertEquals(listOf("stop"), tapped)
        row.show(shown, false, null, null)
        assertTrue(row.says("1 / 8"))
        assertFalse(stop().isVisible)
    }

    @Test
    fun `the page number opens the settings and leaves a gear when there is one page`() {
        row.show(PagePosition(1, 8, true, false, false), false, null, null)
        val number = row.find<InkPageNumber>().single()
        assertEquals("1 / 8", number.text.toString())
        number.performClick()
        row.show(null, false, null, null)
        assertTrue(number.isVisible)
        assertEquals("", number.text.toString())
        assertEquals(InkR.drawable.ic_settings, number.icon)
        number.performClick()
        assertEquals(listOf("settings", "settings"), tapped)
        row.show(null, true, "figure.ai", null)
        assertFalse(number.isVisible)
    }

    @Test
    fun `a page that did not open says why and is tried again`() {
        failure.show(Failure("https://www.figure.ai/", WebRequestError.ERROR_NET_TIMEOUT))
        assertPureBlackAndWhite(render(activity.findViewById(android.R.id.content), A9_WIDTH, A9_HEIGHT))
        assertTrue(failure.says("figure.ai"))
        assertTrue(failure.says(activity.getString(R.string.failed_timeout)))
        failure.find<InkButton>().single().performClick()
        assertEquals(listOf("retry"), tapped)
        failure.show(null)
        assertFalse(failure.isVisible)
    }

    @Test
    fun `an error of no known kind gets the common words`() {
        assertEquals(R.string.load_failed, Failure("https://a.com/", WebRequestError.ERROR_UNKNOWN).reason)
        assertEquals(R.string.failed_offline, Failure("https://a.com/", WebRequestError.ERROR_OFFLINE).reason)
    }
}
