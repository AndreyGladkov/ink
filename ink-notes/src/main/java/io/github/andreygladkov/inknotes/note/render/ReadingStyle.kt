package io.github.andreygladkov.inknotes.note.render

import android.content.Context
import androidx.core.content.edit
import io.github.andreygladkov.ink.inkPrefs

data class ReadingStyle(val textSizeSp: Float, val isLoose: Boolean) {
    val lineSpacing: Float get() = if (isLoose) LOOSE_SPACING else NORMAL_SPACING

    companion object {
        val TEXT_SIZES_SP = listOf(16f, 18f, 21f, 24f)
        private const val DEFAULT_TEXT_SIZE_SP = 18f
        private const val NORMAL_SPACING = 1.05f
        private const val LOOSE_SPACING = 1.3f
        private const val PREF_TEXT_SIZE = "note_text_size_sp"
        private const val PREF_LOOSE = "note_loose_spacing"

        fun of(context: Context) = context.inkPrefs().let {
            ReadingStyle(it.getFloat(PREF_TEXT_SIZE, DEFAULT_TEXT_SIZE_SP), it.getBoolean(PREF_LOOSE, false))
        }

        fun setTextSize(context: Context, sizeSp: Float) = context.inkPrefs().edit { putFloat(PREF_TEXT_SIZE, sizeSp) }

        fun setLoose(context: Context, loose: Boolean) = context.inkPrefs().edit { putBoolean(PREF_LOOSE, loose) }
    }
}
