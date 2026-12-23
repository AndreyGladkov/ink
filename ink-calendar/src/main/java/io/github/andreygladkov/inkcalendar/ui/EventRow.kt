package io.github.andreygladkov.inkcalendar.ui

import android.annotation.SuppressLint
import android.content.Context
import io.github.andreygladkov.ink.ui.InkTitledButton
import io.github.andreygladkov.ink.ui.twoLines

@SuppressLint("ViewConstructor")
class EventRow(context: Context, title: String, detail: String) :
    InkTitledButton(context, title, MAX_TITLE_LINES, content = { shown, oneLine -> twoLines(shown, oneLine(detail)) }) {
    companion object {
        const val MAX_TITLE_LINES = 2
    }
}
