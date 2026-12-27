package io.github.andreygladkov.inkchats

import android.app.Activity
import android.os.Bundle
import io.github.andreygladkov.ink.shared.SharedSettings

/** A screen that is built anew when its colors or text size were changed meanwhile, here or in another Ink app. */
abstract class LookActivity : Activity() {
    private lateinit var look: List<Any>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = SharedSettings.look(this)
    }

    override fun onResume() {
        super.onResume()
        if (SharedSettings.look(this) != look) recreate()
    }
}
