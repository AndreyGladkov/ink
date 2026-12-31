package io.github.andreygladkov.inkbrowser

import androidx.core.net.toUri

object Address {
    private val LOCAL = Regex("""^(localhost|\d{1,3}(\.\d{1,3}){3})([:/?#].*)?$""", RegexOption.IGNORE_CASE)
    private val SCHEME = Regex("^(https?|about|file|view-source):.*", RegexOption.IGNORE_CASE)
    private val WEB_PAGE = Regex("^https?://.+", RegexOption.IGNORE_CASE)
    private val MOBILE_HOST = Regex("""^(https?://)(?:(?:m|mobile)\.([^/?#:.]+\.[^/?#:]+)|([^/?#:.]+\.)m\.([^/?#:.]+\.[^/?#:]+))""", RegexOption.IGNORE_CASE)
    private val HOST = Regex("""^(localhost|\d{1,3}(\.\d{1,3}){3}|[^\s/:?#.]+(\.[^\s/:?#.]+)*\.\p{L}{2,})(:\d+)?([/?#]\S*)?$""", RegexOption.IGNORE_CASE)

    /** What was typed as an address to open: itself, with https when it names a site, or a search for it with [engine]. Routers and other devices on the network seldom have https. */
    fun of(typed: String, engine: SearchEngine): String {
        val text = typed.trim()
        return when {
            SCHEME.matches(text) && ' ' !in text -> text
            HOST.matches(text) && LOCAL.matches(text) -> "http://$text"
            HOST.matches(text) -> "https://$text"
            else -> engine.search(text)
        }
    }

    /** The same page of the site for computers, where the address itself is of the one for phones. */
    fun ofDesktop(url: String): String = MOBILE_HOST.replace(url) { found -> found.groupValues.drop(1).joinToString("") }

    fun isWebPage(url: String): Boolean = WEB_PAGE.matches(url)

    /** A page over plain http, or one over https whose [brokenHost] the engine told of. */
    fun isInsecure(url: String, brokenHost: String?): Boolean = url.startsWith("http://", ignoreCase = true) || brokenHost != null && url.toUri().host.equals(brokenHost, ignoreCase = true)

    fun isSameSite(url: String?, other: String): Boolean = url != null && hostIn(url) == hostIn(other)

    private fun hostIn(url: String) = InkDisplay.siteOf(url)

    /** Where to look for a site typed without a scheme that does not answer over https. */
    fun withoutHttps(typed: String): String? = typed.trim().takeIf { HOST.matches(it) && !LOCAL.matches(it) }?.let { "http://$it" }
}
