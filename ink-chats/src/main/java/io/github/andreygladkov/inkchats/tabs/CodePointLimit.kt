package io.github.andreygladkov.inkchats.tabs

import android.text.InputFilter
import android.text.Spanned

/** Telegram counts an emoji's code points, where Android's own filter counts its twice as many UTF-16 units. */
class CodePointLimit(private val max: Int) : InputFilter {
    override fun filter(source: CharSequence, start: Int, end: Int, dest: Spanned, dstart: Int, dend: Int): CharSequence? {
        val kept = Character.codePointCount(dest, 0, dstart) + Character.codePointCount(dest, dend, dest.length)
        val room = (max - kept).coerceAtLeast(0)
        if (Character.codePointCount(source, start, end) <= room) return null
        return source.subSequence(start, Character.offsetByCodePoints(source, start, room))
    }
}
