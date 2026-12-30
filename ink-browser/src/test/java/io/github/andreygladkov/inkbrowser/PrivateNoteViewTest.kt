package io.github.andreygladkov.inkbrowser

import android.app.Activity
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.render
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SMALL_QUALIFIERS)
class PrivateNoteViewTest {
    private val note = PrivateNoteView(Robolectric.buildActivity(Activity::class.java).setup().get())

    @Test
    fun `the note is whole over the keyboard and grows back without it`() {
        render(note, SMALL_WIDTH, ROOM_OVER_KEYBOARD)
        assertTrue(note.layout.height <= note.height - note.paddingTop - note.paddingBottom)
        assertTrue(note.textScale < 1f)
        render(note, SMALL_WIDTH, 640)
        assertEquals(1f, note.textScale)
    }

    private companion object {
        const val ROOM_OVER_KEYBOARD = 184
    }
}
