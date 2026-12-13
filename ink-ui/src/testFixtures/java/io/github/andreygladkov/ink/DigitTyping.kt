package io.github.andreygladkov.ink

import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import io.github.andreygladkov.ink.ui.DigitField

/** Types [digits] into the one digit field under this view, as the system keyboard's number pad would. */
fun View.typeDigits(digits: String) {
    digitField().commitText(digits, 1)
}

fun View.eraseDigit() {
    digitField().deleteSurroundingText(1, 0)
}

private fun View.digitField(): InputConnection = find<DigitField>().single { it.isShown }.onCreateInputConnection(EditorInfo())
