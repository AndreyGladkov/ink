package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.text.SpannableString
import android.text.style.URLSpan
import android.view.View
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.pixels
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class BubbleViewTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun drawn(text: CharSequence) = BubbleView(context, 1f).run {
        this.text = text
        measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        layout(0, 0, measuredWidth, measuredHeight)
        createBitmap(width, height).also { draw(Canvas(it).apply { drawColor(Color.WHITE) }) }
    }

    @Test
    fun `a link is underlined on each of its lines in pure black`() {
        val words = "Читать тут очень длинную ссылку на несколько строк"
        val plain = drawn(words)
        val linked = drawn(SpannableString(words).apply { setSpan(URLSpan("https://example.com/"), 7, words.length, 0) })
        assertPureBlackAndWhite(linked)
        assertEquals(plain.height, linked.height)
        val rows = (0 until linked.height).filter { y -> (0 until linked.width).count { x -> linked.getPixel(x, y) == Color.BLACK && plain.getPixel(x, y) != Color.BLACK } > 20 }
        assertTrue(rows.zipWithNext().count { (one, next) -> next - one > 1 } >= 1, rows.toString())
        assertTrue(linked.pixels().count { it == Color.BLACK } > plain.pixels().count { it == Color.BLACK })
    }
}
