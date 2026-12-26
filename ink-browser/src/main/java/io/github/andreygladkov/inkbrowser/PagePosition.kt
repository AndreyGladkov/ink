package io.github.andreygladkov.inkbrowser

import org.json.JSONObject

data class PagePosition(val page: Int, val pages: Int, val atStart: Boolean, val atEnd: Boolean, val isZoomed: Boolean) {
    companion object {
        fun of(message: Any?): PagePosition? {
            val told = message as? JSONObject ?: return null
            val page = told.optInt("page")
            val pages = told.optInt("pages")
            if (page < 1 || pages < page) return null
            return PagePosition(page, pages, told.optBoolean("atStart"), told.optBoolean("atEnd"), told.optBoolean("zoomed"))
        }
    }
}
