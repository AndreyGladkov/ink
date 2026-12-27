package io.github.andreygladkov.inkbrowser

import android.content.Intent
import androidx.core.net.toUri
import java.net.URISyntaxException

/** A link that is no page and belongs to another app: the [intent] to open it with, and what to open when there is no such app. */
class AppLink(val intent: Intent?, val instead: String?) {
    val webInstead get() = instead?.takeIf(::isWeb)

    companion object {
        private val NOTHING = AppLink(null, null)
        private val OWN_FILES = setOf("file", "content")

        /** Android crashes the app that hands another more than about a megabyte. */
        private const val LONGEST = 100_000
        private const val FALLBACK = "browser_fallback_url"
        private val OF_ENGINE = setOf("http", "https", "about", "data", "blob", "file", "javascript", "view-source", "resource", "chrome", "ftp", "ws", "wss")

        /** Apps answer these without saying that a browser may ask them. */
        private val COMMON = setOf("mailto", "tel", "sms", "smsto", "geo", "tg", "market")

        fun isForApps(url: String): Boolean {
            val scheme = schemeOf(url) ?: return false
            return scheme !in OF_ENGINE && !scheme.startsWith("moz-")
        }

        fun of(url: String, ownPackage: String): AppLink = when (val scheme = schemeOf(url).takeIf { url.length <= LONGEST }) {
            null -> NOTHING
            "intent" -> ofIntent(url, ownPackage)
            else -> AppLink(Intent(Intent.ACTION_VIEW, url.toUri()).apply { if (scheme !in COMMON) addCategory(Intent.CATEGORY_BROWSABLE) }, null)
        }

        /** A site writes this intent, so it may name no component of an app, only what the app opens to any browser. */
        private fun ofIntent(url: String, ownPackage: String): AppLink {
            val intent = try {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
            } catch (_: URISyntaxException) {
                return NOTHING
            } catch (_: IllegalArgumentException) {
                return NOTHING
            }
            if (intent.data?.scheme?.lowercase() in OWN_FILES) return NOTHING
            val fallback = intent.getStringExtra(FALLBACK)?.takeIf(::isWeb)
            val page = intent.dataString?.takeIf(::isWeb)
            val app = intent.`package`
            intent.removeExtra(FALLBACK)
            intent.addCategory(Intent.CATEGORY_BROWSABLE)
            intent.component = null
            intent.selector = null
            intent.flags = 0
            val isOwn = page != null && (app == null || app == ownPackage)
            return AppLink(intent.takeUnless { isOwn }, (if (isOwn) page else fallback ?: page) ?: app?.let { "market://details?id=$it" })
        }

        private fun schemeOf(url: String) = url.substringBefore(':', "").lowercase().ifEmpty { null }

        private fun isWeb(url: String) = schemeOf(url).let { it == "http" || it == "https" }
    }
}
