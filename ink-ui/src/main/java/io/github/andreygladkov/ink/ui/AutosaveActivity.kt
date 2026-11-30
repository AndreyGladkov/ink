package io.github.andreygladkov.ink.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.window.OnBackInvokedDispatcher

abstract class AutosaveActivity : Activity() {
    private var shownWhenRefused: Any? = null

    protected abstract fun save(): Boolean

    protected abstract fun shown(): Any

    /** Backing out again without changing anything leaves an unsavable screen as it was, so nobody gets stuck on it. */
    protected fun leave() {
        if (isFinishing) return
        if (save()) return finish()
        val current = shown()
        if (current == shownWhenRefused) finish() else shownWhenRefused = current
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // With predictive back (opted in on API 33–35, the default for targetSdk 36 on API 36) back reaches only
        // registered callbacks; otherwise only onBackPressed. The callback is ignored when not opted in.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { leave() }
        }
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = leave()
}
