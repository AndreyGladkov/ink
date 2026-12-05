package io.github.andreygladkov.inkmusic

import android.app.Application
import io.github.andreygladkov.ink.eink.StemFit

class InkMusicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StemFit.attach(this)
    }
}
