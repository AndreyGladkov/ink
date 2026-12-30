package io.github.andreygladkov.inkbrowser

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import org.mozilla.geckoview.ExperimentalGeckoViewApi
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.StorageController.ClearFlags
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/** One for the process, as GeckoView allows no second runtime in it. */
class Engine(context: Context, textPercent: Int) {
    val runtime: GeckoRuntime = GeckoRuntime.create(context, GeckoRuntimeSettings.Builder()
        .consoleOutput(BuildConfig.DEBUG)
        .remoteDebuggingEnabled(BuildConfig.DEBUG)
        .forceUserScalableEnabled(true)
        .build())

    val web = GeckoWebExecutor(runtime)

    private val inkDisplay: GeckoResult<WebExtension> = runtime.webExtensionController.ensureBuiltIn(INK_DISPLAY, INK_DISPLAY_ID).then(::alsoInPrivateTabs)

    /** An extension is left out of private pages until allowed there, and without it they could not be turned. Allowing it turns it off and on again, and the app may be closed in between. */
    private fun alsoInPrivateTabs(extension: WebExtension?): GeckoResult<WebExtension> {
        if (extension == null) return GeckoResult.fromValue(null)
        val controller = runtime.webExtensionController
        if (extension.metaData.allowedInPrivateBrowsing) return if (extension.metaData.enabled) GeckoResult.fromValue(extension) else controller.enable(extension, WebExtensionController.EnableSource.USER)
        return controller.setAllowedInPrivateBrowsing(extension, true).then({ GeckoResult.fromValue(it ?: extension) }) { GeckoResult.fromValue(extension) }
    }

    fun whenInkDisplayIsIn(use: (WebExtension?) -> Unit) = inkDisplay.accept(use) { error ->
        Log.e("InkBrowser", "Ink Display is not installed", error)
        use(null)
    }

    init {
        colorMatches()
        scaleText(textPercent)
    }

    fun scaleText(percent: Int) {
        runtime.settings.fontSizeFactor = percent / 100f
    }

    /** All that sites keep, but not what the reader answered them, such as about the location. */
    fun clearSiteData(): GeckoResult<Void> = runtime.storageController.clearData(ClearFlags.COOKIES or ClearFlags.DOM_STORAGES or ClearFlags.AUTH_SESSIONS or ClearFlags.ALL_CACHES)

    @OptIn(markerClass = [ExperimentalGeckoViewApi::class])
    private fun colorMatches() {
        MATCH_COLORS.forEach { (name, color) -> GeckoPreferenceController.setGeckoPref(name, color, GeckoPreferenceController.PREF_BRANCH_USER) }
    }

    /**
     * Changes the answer the engine already has. It has to be the engine's own record: the one that comes with a site's question
     * lacks the key of the site in GeckoView 162, and a change made with it is lost without a word.
     */
    fun keepLocationAnswer(url: String, value: Int, isPrivate: Boolean) = runtime.storageController.getPermissions(url, isPrivate).accept { kept ->
        kept?.firstOrNull { it.permission == SiteLocation.GEOLOCATION }?.let { runtime.storageController.setPermission(it, value) }
    }

    companion object {
        /** The engine's own colors turn gray with the page, and the match being looked at then comes out paler than the others. */
        private val MATCH_COLORS = mapOf(
            "ui.textSelectAttentionBackground" to "#000000",
            "ui.textSelectAttentionForeground" to "#ffffff",
            "ui.textHighlightBackground" to "#cccccc",
            "ui.textHighlightForeground" to "#000000",
        )
        private const val INK_DISPLAY = "resource://android/assets/ink-display/"
        private const val INK_DISPLAY_ID = "ink-display@andreygladkov"
    }
}
