package io.github.andreygladkov.inkbrowser

import android.app.Activity
import android.text.Spanned
import android.view.View
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.ui.IconSpan
import io.github.andreygladkov.ink.ui.InkPageNumber
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PageRowTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val row = PageRow(activity, View(activity), View(activity), {}, {}, {}) {}
    private val number = row.find<InkPageNumber>().single()

    @Test
    fun `a lock stands before the page number`() {
        show(isSecure = true)
        assertEquals(1, locks().size)
        assertTrue(number.text.endsWith("1 / 2"))
        assertEquals("Settings, the connection is secure", number.contentDescription)
    }

    @Test
    fun `the lock changes with the connection though the number stays`() {
        show(isSecure = true)
        val closed = locks().single()
        show(isSecure = false)
        assertNotEquals(closed, locks().single())
        assertEquals("Settings, the connection is not secure", number.contentDescription)
    }

    @Test
    fun `a page that fits the screen has the lock alone`() {
        show(isSecure = true, pages = 1)
        assertEquals(1, number.text.length)
        assertEquals(1, locks().size)
        assertNotEquals(0, number.icon)
        number.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        assertTrue(number.layout.height >= number.textSize)
    }

    @Test
    fun `in little room the number shrinks and stays whole`() {
        show(isSecure = true, pages = 158)
        number.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val room = number.measuredWidth * 4 / 5
        number.measure(View.MeasureSpec.makeMeasureSpec(room, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
        assertEquals(1, number.layout.lineCount)
        assertTrue(number.textScale < InkStyle.SECONDARY_SCALE)
    }

    @Test
    fun `without a site there is no lock`() {
        show(isSecure = true)
        show(isSecure = null)
        assertEquals("1 / 2", number.text.toString())
        assertEquals("Settings", number.contentDescription)
    }

    private fun show(isSecure: Boolean?, pages: Int = 2) =
        row.show(PagePosition(1, pages, atStart = true, atEnd = false, isZoomed = false), isLoading = false, opening = null, problem = null, isSecure)

    private fun locks() = (number.text as? Spanned)?.getSpans(0, number.text.length, IconSpan::class.java).orEmpty()
}
