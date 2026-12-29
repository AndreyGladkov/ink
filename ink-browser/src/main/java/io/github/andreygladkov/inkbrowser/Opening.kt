package io.github.andreygladkov.inkbrowser

import org.mozilla.geckoview.WebRequestError

/** Follows a page from the tap on its link until it is seen or fails, while the page before it is still shown. */
class Opening {
    /** The address on its way, until something of it is seen. */
    var url: String? = null
        private set

    /** What did not open, for the reader to see why and to try again. */
    var failure: Failure? = null
        private set

    /** Whether the page before is still the one shown, and stays so if the reader does not wait. */
    var isAwaited = false
        private set
    private var overHttps: Failure? = null

    fun begin(url: String) {
        this.url = url
        isAwaited = true
        failure = null
        if (overHttps?.withoutHttps?.let(url::startsWith) != true) overHttps = null
    }

    /** False for an address the [shown] page gave itself while another is awaited. */
    fun arrive(url: String, shown: String?): Boolean {
        if (isAwaited && shown != null && !Address.isSameSite(url, this.url.orEmpty()) && Address.isSameSite(url, shown)) return false
        isAwaited = false
        failure = null
        overHttps = null
        return true
    }

    /** The address to try instead, which is given only once; [withoutHttps] is the one for a site typed without a scheme. */
    fun fail(url: String, code: Int, withoutHttps: String?): String? {
        val before = overHttps
        overHttps = null
        if (withoutHttps != null && code in NO_HTTPS && Address.isSameSite(url, withoutHttps)) {
            overHttps = Failure(url, code, withoutHttps)
            return withoutHttps
        }
        failure = before?.copy(code = code) ?: Failure(url, code, withoutHttps)
        end()
        return null
    }

    fun end() {
        url = null
        isAwaited = false
    }

    /** Leaves words in place of the page when there is none to stay on. */
    fun stop(leftWithout: String?) {
        overHttps = null
        if (leftWithout != null) failure = Failure(leftWithout, Failure.STOPPED)
        end()
    }

    private companion object {
        val NO_HTTPS = setOf(WebRequestError.ERROR_CONNECTION_REFUSED, WebRequestError.ERROR_NET_TIMEOUT, WebRequestError.ERROR_NET_RESET)
    }
}
