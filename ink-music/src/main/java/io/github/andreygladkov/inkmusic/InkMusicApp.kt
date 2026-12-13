package io.github.andreygladkov.inkmusic

import android.app.Application
import io.github.andreygladkov.ink.eink.InkPixels
import io.github.andreygladkov.ink.eink.StemFit
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.TagIndex

class InkMusicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StemFit.attach(this)
        InkPixels.attach(this)
        MusicPixelIcons.register()
        TagIndex.attach(this)
        Libraries.attach(this)
    }
}
