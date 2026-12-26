package io.github.andreygladkov.inkbrowser

import android.content.Context
import android.util.Log
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.WebExtension

/** One for the process, as GeckoView allows no second runtime in it. */
class Engine(context: Context) {
    val runtime: GeckoRuntime = GeckoRuntime.create(context, GeckoRuntimeSettings.Builder()
        .consoleOutput(BuildConfig.DEBUG)
        .remoteDebuggingEnabled(BuildConfig.DEBUG)
        .forceUserScalableEnabled(true)
        .build())

    val web = GeckoWebExecutor(runtime)

    private val inkDisplay: GeckoResult<WebExtension> = runtime.webExtensionController.ensureBuiltIn(INK_DISPLAY, INK_DISPLAY_ID)

    fun whenInkDisplayIsIn(use: (WebExtension?) -> Unit) = inkDisplay.accept(use) { error ->
        Log.e("InkBrowser", "Ink Display is not installed", error)
        use(null)
    }

    companion object {
        private const val INK_DISPLAY = "resource://android/assets/ink-display/"
        private const val INK_DISPLAY_ID = "ink-display@andreygladkov"
    }
}
