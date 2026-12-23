package io.github.andreygladkov.ink.ui

import android.content.Context
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager

/**
 * Digits typed on the system keyboard's number pad, handed to [onKey] and [onErase] one at a time. The owner shows
 * what they make, so an entry like a time keeps its own shape rather than becoming editable text with a cursor.
 */
class DigitField(context: Context, private val onKey: (String) -> Unit, private val onErase: () -> Unit) : InkTextView(context) {
    var onDone: (() -> Unit)? = null
    private var isKeyboardAwaited = false

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        // In touch mode the first tap on a view that is focusable in touch mode only takes the focus and is not a click.
        setOnFocusChangeListener { _, focused -> if (focused && hasWindowFocus()) openKeyboard() }
        setOnClickListener { showKeyboard() }
    }

    fun showKeyboard() {
        requestFocus()
        if (hasWindowFocus()) openKeyboard() else isKeyboardAwaited = true
    }

    /** The system ignores a request for the keyboard from a window without the focus, as one still opening is. */
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        openAwaitedKeyboard()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        openAwaitedKeyboard()
    }

    private fun openAwaitedKeyboard() {
        if (!isKeyboardAwaited || !hasWindowFocus()) return
        isKeyboardAwaited = false
        openKeyboard()
    }

    private fun openKeyboard() {
        post { keyboard().showSoftInput(this, InputMethodManager.SHOW_IMPLICIT) }
    }

    fun hideKeyboard() {
        isKeyboardAwaited = false
        keyboard().hideSoftInputFromWindow(windowToken, 0)
        clearFocus()
    }

    override fun onCheckIsTextEditor() = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_NUMBER
        outAttrs.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        return Connection()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val done = onDone
        when {
            keyCode == KeyEvent.KEYCODE_DEL -> onErase()
            keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> onKey((keyCode - KeyEvent.KEYCODE_0).toString())
            keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> onKey((keyCode - KeyEvent.KEYCODE_NUMPAD_0).toString())
            (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) && done != null -> done()
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    private fun type(text: CharSequence) = text.filter(Char::isDigit).forEach { onKey(it.toString()) }

    private fun keyboard() = context.getSystemService(InputMethodManager::class.java)

    /**
     * There is no editable text behind the field, so a keyboard that composes is given its digits only once the
     * composition ends, and a deletion of text before the cursor erases that many digits.
     */
    private inner class Connection : BaseInputConnection(this, false) {
        private var composing: CharSequence = ""

        override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
            composing = ""
            type(text)
            return true
        }

        override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean {
            composing = text
            return true
        }

        override fun finishComposingText(): Boolean {
            type(composing)
            composing = ""
            return true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            repeat(beforeLength) { onErase() }
            return true
        }

        override fun performEditorAction(actionCode: Int): Boolean {
            onDone?.invoke() ?: hideKeyboard()
            return true
        }
    }
}
