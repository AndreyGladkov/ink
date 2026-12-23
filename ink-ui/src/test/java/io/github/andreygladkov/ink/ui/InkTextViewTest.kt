package io.github.andreygladkov.ink.ui

import android.content.Context
import android.text.Layout
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InkTextViewTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun aFittedLineShrinksToItsWidthAndGrowsBack() {
        val line = InkTextView(context).apply {
            layoutParams = ViewGroup.LayoutParams(400, ViewGroup.LayoutParams.WRAP_CONTENT)
            maxLines = 1
            fittedScale = 3f
            text = TabularDigits.apply("05:00")
        }
        render(line, width = 400, height = 200)
        assertEquals(3f, line.textScale)

        line.text = TabularDigits.apply("12:34:56.78")
        assertTrue(line.isLayoutRequested)
        render(line, width = 400, height = 200)
        assertTrue(line.textScale < 3f)
        assertTrue(Layout.getDesiredWidth(line.text, line.paint) <= 400)

        line.text = TabularDigits.apply("05:00")
        render(line, width = 400, height = 200)
        assertEquals(3f, line.textScale)
    }
}
