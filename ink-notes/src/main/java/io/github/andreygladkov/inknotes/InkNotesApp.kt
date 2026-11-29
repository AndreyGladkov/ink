package io.github.andreygladkov.inknotes

import android.app.Application
import io.github.andreygladkov.ink.eink.StemFit
import io.github.andreygladkov.inknotes.index.NoteIndex

class InkNotesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StemFit.attach(this)
        NoteIndex.attach(this)
    }
}
