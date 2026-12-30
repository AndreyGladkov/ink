package io.github.andreygladkov.inkbrowser

import android.content.Context
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.andreygladkov.ink.inkPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.net.IDN

/** Whether pages are made black and white, and the sites shown in their own colors; the extension gets it with every page. */
class InkDisplay(private val context: Context) {
    var isOn: Boolean
        get() = context.inkPrefs().getBoolean(PREF_ON, true)
        set(value) = context.inkPrefs().edit { putBoolean(PREF_ON, value) }

    private var ownColors: Set<String>
        get() = context.inkPrefs().getStringSet(PREF_OWN_COLORS, null).orEmpty()
        set(value) = context.inkPrefs().edit { putStringSet(PREF_OWN_COLORS, value) }

    fun hasOwnColors(url: String): Boolean = siteOf(url)?.let { site -> ownColors.any { site.isIn(it) } } ?: false

    fun setOwnColors(url: String, has: Boolean) {
        val site = siteOf(url) ?: return
        ownColors = if (has) ownColors + site else ownColors.filterNot { site.isIn(it) }.toSet()
    }

    fun message(): JSONObject = JSONObject().put("display", JSONObject().put("enabled", isOn).put("excluded", JSONArray(ownColors.sorted())))

    private fun String.isIn(site: String) = this == site || endsWith(".$site")

    companion object {
        private const val PREF_ON = "black_and_white_pages"
        private const val PREF_OWN_COLORS = "sites_in_color"

        /** The site as the extension sees it, with a name of other letters than Latin in its ASCII form. */
        fun siteOf(url: String): String? = hostOf(url)?.let { host ->
            try {
                IDN.toASCII(host)
            } catch (_: IllegalArgumentException) {
                host
            }
        }

        /** Null for what is no web page. */
        fun hostOf(url: String): String? {
            val uri = url.toUri()
            if (uri.scheme != "http" && uri.scheme != "https") return null
            return uri.host?.lowercase()?.removePrefix("www.")?.ifEmpty { null }
        }
    }
}
