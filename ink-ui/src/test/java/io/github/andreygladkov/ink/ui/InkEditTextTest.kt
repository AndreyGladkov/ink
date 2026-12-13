package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.text.InputType
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InkEditTextTest {
    @Test fun spellCheckStaysOffEvenWhenTheKeyboardMaySuggest() {
        val field = InkEditText(ApplicationProvider.getApplicationContext<Context>())
        field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        assertFalse(field.isSuggestionsEnabled)
    }

    @Test fun theHintShowsOnlyWhileTheFieldIsNotTypedInto() {
        val field = InkEditText(ApplicationProvider.getApplicationContext<Context>()).apply { hint = "Название" }
        assertEquals(Color.BLACK, field.currentHintTextColor)
        assertTrue(field.requestFocus())
        assertEquals(Color.TRANSPARENT, field.currentHintTextColor)
        field.clearFocus()
        assertEquals(Color.BLACK, field.currentHintTextColor)
    }

    @Test fun aFocusedFieldShowsASteadyCaretWhereTheTextGoes() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val field = InkEditText(activity)
        activity.setContentView(FrameLayout(activity).apply { addView(field) })
        field.requestFocus()
        assertTrue(field.isFocused)

        val empty = render(field, width = 600, height = 120)
        assertEquals(listOf(field.compoundPaddingLeft), caretColumns(field, empty))

        field.setText("Ink")
        field.setSelection(3)
        val end = field.compoundPaddingLeft + field.layout.getPrimaryHorizontal(3).toInt()
        assertTrue(end in caretColumns(field, render(field, width = 600, height = 120)))

        field.setSelection(0, 3)
        assertTrue(caretColumns(field, render(field, width = 600, height = 120)).none { it >= end })

        field.setSelection(3)
        field.clearFocus()
        assertTrue(caretColumns(field, render(field, width = 600, height = 120)).isEmpty())
    }

    /** The columns black from the top of the text line to its bottom, which letters alone never are. */
    private fun caretColumns(field: InkEditText, bitmap: Bitmap): List<Int> {
        val line = Rect().also { field.getLineBounds(0, it) }
        val black = (0 until bitmap.width).filter { x -> (line.top until line.bottom).all { bitmap.getPixel(x, it) == Color.BLACK } }
        return black.filter { it - 1 !in black }
    }
}
