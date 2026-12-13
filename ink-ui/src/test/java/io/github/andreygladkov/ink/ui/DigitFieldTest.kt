package io.github.andreygladkov.ink.ui

import android.content.Context
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class DigitFieldTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val typed = StringBuilder()
    private var done = 0
    private val field = DigitField(context, onKey = { typed.append(it) }, onErase = { typed.append('<') }).apply { onDone = { done++ } }

    @Test fun committedTextGivesItsDigitsOneByOne() {
        field.onCreateInputConnection(EditorInfo()).commitText("1a2 3", 1)
        assertEquals("123", typed.toString())
    }

    @Test fun aCompositionIsTypedOnceWhenItEnds() {
        val connection = field.onCreateInputConnection(EditorInfo())
        connection.setComposingText("4", 1)
        connection.setComposingText("45", 1)
        assertEquals("", typed.toString())
        connection.finishComposingText()
        assertEquals("45", typed.toString())
    }

    @Test fun deletingBeforeTheCursorErasesThatManyDigits() {
        field.onCreateInputConnection(EditorInfo()).deleteSurroundingText(2, 0)
        assertEquals("<<", typed.toString())
    }

    @Test fun keysFromAHardwareOrNumberPadAreTypedToo() {
        listOf(KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_NUMPAD_8, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_ENTER)
            .forEach { field.onKeyDown(it, KeyEvent(KeyEvent.ACTION_DOWN, it)) }
        assertEquals("78<", typed.toString())
        assertEquals(1, done)
    }
}
