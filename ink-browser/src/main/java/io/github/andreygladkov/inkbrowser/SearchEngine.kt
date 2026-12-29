package io.github.andreygladkov.inkbrowser

import androidx.annotation.StringRes
import java.net.URLEncoder

enum class SearchEngine(@StringRes val title: Int, private val address: String) {
    DUCKDUCKGO(R.string.search_duckduckgo, "https://duckduckgo.com/?q="),
    GOOGLE(R.string.search_google, "https://www.google.com/search?q="),
    YANDEX(R.string.search_yandex, "https://yandex.ru/search/?text=");

    fun search(words: String): String = address + URLEncoder.encode(words, "UTF-8")
}
