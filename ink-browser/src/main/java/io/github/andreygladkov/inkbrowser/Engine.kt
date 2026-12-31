package io.github.andreygladkov.inkbrowser

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.edit
import io.github.andreygladkov.ink.inkPrefs
import org.mozilla.geckoview.ContentBlocking.CookieBehavior
import org.mozilla.geckoview.ContentBlocking.EtpLevel
import org.mozilla.geckoview.ExperimentalGeckoViewApi
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.StorageController.ClearFlags
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/** One for the process, as GeckoView allows no second runtime in it. */
class Engine(private val context: Context, textPercent: Int, blocking: Blocking, onAdBlocker: () -> Unit) {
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

    val adBlocker = AdBlocker(::setAdBlocker, onAdBlocker)

    init {
        colorMatches()
        scaleText(textPercent)
        allowAdBlocker()
        block(blocking)
    }

    fun scaleText(percent: Int) {
        runtime.settings.fontSizeFactor = percent / 100f
    }

    /** Pages already open go on as they were loaded. */
    fun block(blocking: Blocking) {
        val isOn = blocking != Blocking.NOTHING
        runtime.settings.contentBlocking
            .setAntiTracking(blocking.categories)
            .setEnhancedTrackingProtectionLevel(if (isOn) EtpLevel.DEFAULT else EtpLevel.NONE)
            .setCookieBehavior(if (isOn) CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS else CookieBehavior.ACCEPT_NON_TRACKERS)
        adBlocker.want(blocking.hasAdBlocker)
    }

    fun keepTrackerAnswer(site: ContentPermission, value: Int) = runtime.storageController.setPermission(site, value)

    /** The engine asks before it takes an extension in; the reader has agreed to this one in the settings. */
    private fun allowAdBlocker() {
        runtime.webExtensionController.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(extension: WebExtension, permissions: Array<out String>, origins: Array<out String>, dataCollection: Array<out String>): GeckoResult<WebExtension.PermissionPromptResponse> {
                val isAgreed = extension.id == AD_BLOCKER_ID
                return GeckoResult.fromValue(WebExtension.PermissionPromptResponse(isAgreed, isAgreed, false))
            }
        }
    }

    private fun setAdBlocker(isOn: Boolean): GeckoResult<WebExtension> {
        val controller = runtime.webExtensionController
        return controller.list().then { all ->
            val kept = all?.find { it.id == AD_BLOCKER_ID }
            when {
                kept == null -> if (isOn) controller.install(AD_BLOCKER, WebExtensionController.INSTALLATION_METHOD_MANAGER) else GeckoResult.fromValue(null)
                !isOn -> if (kept.metaData.enabled) controller.disable(kept, WebExtensionController.EnableSource.USER) else GeckoResult.fromValue(kept)
                kept.metaData.enabled -> GeckoResult.fromValue(kept.also(::updateDaily))
                else -> controller.enable(kept, WebExtensionController.EnableSource.USER)
            }
        }
    }

    /** GeckoView leaves it to the app to look for new versions of extensions. */
    private fun updateDaily(extension: WebExtension) {
        val now = System.currentTimeMillis()
        if (now - context.inkPrefs().getLong(PREF_AD_BLOCKER_CHECKED, 0) in 0 until DAY_MS) return
        runtime.webExtensionController.update(extension).accept({ context.inkPrefs().edit { putLong(PREF_AD_BLOCKER_CHECKED, now) } }) { Log.w("InkBrowser", "uBlock Origin is not updated", it) }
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
        private const val AD_BLOCKER = "https://addons.mozilla.org/android/downloads/latest/ublock-origin/latest.xpi"
        private const val AD_BLOCKER_ID = "uBlock0@raymondhill.net"
        private const val PREF_AD_BLOCKER_CHECKED = "ad_blocker_checked"
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        private const val INK_DISPLAY = "resource://android/assets/ink-display/"
        private const val INK_DISPLAY_ID = "ink-display@andreygladkov"
    }
}
