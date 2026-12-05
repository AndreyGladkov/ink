package io.github.andreygladkov.ink.ui

import android.content.Context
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class DigitKeypadTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun theEraseKeyFillsItsRowLikeTheDigits() {
        val keypad = DigitKeypad(context, onKey = {}, onErase = {})
        render(keypad, width = 600, height = 1000)
        val row = keypad.getChildAt(keypad.childCount - 1) as ViewGroup
        val keys = (0 until row.childCount).map(row::getChildAt)
        keys.forEach { key ->
            assertEquals(0, key.top, "top of ${key.contentDescription ?: (key as InkButton).text}")
            assertEquals(row.height, key.bottom, "bottom of ${key.contentDescription ?: (key as InkButton).text}")
        }
    }
}
