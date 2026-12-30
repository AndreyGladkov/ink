package io.github.andreygladkov.inkbrowser

import android.app.Application
import io.github.andreygladkov.ink.eink.StemFit

class InkBrowserApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StemFit.attach(this)
    }
}
