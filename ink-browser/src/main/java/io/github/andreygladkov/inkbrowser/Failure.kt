package io.github.andreygladkov.inkbrowser

import androidx.annotation.StringRes
import org.mozilla.geckoview.WebRequestError

/** [withoutHttps] is where to look again if the site does not answer over https the next time either. */
data class Failure(val url: String, val code: Int, val withoutHttps: String? = null) {
    @get:StringRes
    val reason: Int
        get() = when (code) {
            STOPPED -> R.string.failed_stopped
            WebRequestError.ERROR_NET_TIMEOUT -> R.string.failed_timeout
            WebRequestError.ERROR_UNKNOWN_HOST -> R.string.failed_unknown_host
            WebRequestError.ERROR_OFFLINE -> R.string.failed_offline
            WebRequestError.ERROR_CONNECTION_REFUSED, WebRequestError.ERROR_NET_RESET, WebRequestError.ERROR_NET_INTERRUPT -> R.string.failed_connection
            WebRequestError.ERROR_SECURITY_SSL, WebRequestError.ERROR_SECURITY_BAD_CERT, WebRequestError.ERROR_BAD_HSTS_CERT -> R.string.failed_security
            else -> R.string.load_failed
        }

    companion object {
        const val STOPPED = -1
    }
}
