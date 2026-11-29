package io.github.andreygladkov.inknotes.note

import android.content.Context
import androidx.core.content.edit
import io.github.andreygladkov.inknotes.note.render.ReadingPlace

object ReadingMemory {
    private const val FILE = "note_places"
    private const val LAST_PATH = "last_path"
    private const val LAST_DOCUMENT = "last_document"
    private const val PLACE = "place:"

    class LastNote(val path: String, val documentId: String)

    fun place(context: Context, path: String): ReadingPlace = ReadingPlace.parse(prefs(context).getString(PLACE + path, null)) ?: ReadingPlace.START

    fun savePlace(context: Context, path: String, place: ReadingPlace) = prefs(context).edit { putString(PLACE + path, place.toString()) }

    fun lastNote(context: Context): LastNote? {
        val prefs = prefs(context)
        val path = prefs.getString(LAST_PATH, null) ?: return null
        val document = prefs.getString(LAST_DOCUMENT, null) ?: return null
        return LastNote(path, document)
    }

    fun setLastNote(context: Context, path: String, documentId: String) = prefs(context).edit {
        putString(LAST_PATH, path)
        putString(LAST_DOCUMENT, documentId)
    }

    fun clearLastNote(context: Context) = prefs(context).edit {
        remove(LAST_PATH)
        remove(LAST_DOCUMENT)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
