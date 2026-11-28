package io.github.andreygladkov.inknotes

import android.app.Application
import io.github.andreygladkov.ink.eink.StemFit

class InkNotesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StemFit.attach(this)
    }
}
