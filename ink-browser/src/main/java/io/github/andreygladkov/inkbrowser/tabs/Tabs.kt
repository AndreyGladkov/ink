package io.github.andreygladkov.inkbrowser.tabs

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The open tabs in the order they are listed; there is always one, and one of them is the current. */
class Tabs(restored: List<Tab> = emptyList(), currentId: Long? = null, restoredClosed: List<Tab> = emptyList()) {
    private val tabs = restored.toMutableList()
    private val closedTabs = restoredClosed.toMutableList()
    private var nextId = ((restored + restoredClosed).maxOfOrNull { it.id } ?: 0) + 1

    val all: List<Tab> get() = tabs

    /** Those that can be brought back, the last closed first. */
    val closed: List<Tab> get() = closedTabs

    var current: Tab = tabs.find { it.id == currentId } ?: tabs.lastOrNull() ?: blank()
        private set

    private fun blank(isPrivate: Boolean = false) = Tab(nextId++, isPrivate = isPrivate).also(tabs::add)

    fun find(id: Long) = tabs.find { it.id == id }

    fun select(tab: Tab) {
        if (tab in tabs) current = tab
    }

    /** A blank tab, the one there already is or a new one; there are never two of them. */
    fun openBlank(isPrivate: Boolean = false): Tab {
        tabs.removeAll { it.isBlank && it.isPrivate != isPrivate }
        return (tabs.find { it.isBlank } ?: blank(isPrivate)).also { current = it }
    }

    fun openFrom(opener: Tab, url: String): Tab = Tab(nextId++, url.ifEmpty { Tab.UNNAMED }, openerId = opener.id, isPrivate = opener.isPrivate, isDesktop = opener.isDesktop).also {
        tabs.add(tabs.indexOf(opener) + 1, it)
        current = it
    }

    /** Closing the current tab leads back to the one that opened it, or to its neighbour. */
    fun close(tab: Tab) {
        val index = tabs.indexOf(tab).takeIf { it >= 0 } ?: return
        tabs.removeAt(index)
        if (tab !== current) return
        current = tab.openerId?.let(::find) ?: tabs.getOrNull(index) ?: tabs.lastOrNull() ?: blank()
    }

    fun keepClosed(tab: Tab) {
        if (!tab.isKept) return
        closedTabs.remove(tab)
        closedTabs.add(0, tab)
        if (closedTabs.size > MAX_CLOSED) closedTabs.removeAt(closedTabs.lastIndex)
    }

    fun reopen(tab: Tab) {
        if (!closedTabs.remove(tab)) return
        tabs.removeAll { it.isBlank }
        val opener = tabs.indexOfFirst { it.id == tab.openerId }
        tabs.add(if (opener < 0) tabs.size else opener + 1, tab)
        current = tab
    }

    fun forgetClosed(isForgotten: (Tab) -> Boolean = { true }) {
        closedTabs.removeAll(isForgotten)
    }

    fun toJson(): String = JSONObject()
        .put("current", current.id)
        .put("tabs", toJson(tabs.filter { it.isKept }))
        .put("closed", toJson(closedTabs))
        .toString()

    companion object {
        fun fromJson(json: String): Tabs = try {
            val saved = JSONObject(json)
            Tabs(tabsIn(saved.getJSONArray("tabs")), saved.optLong("current"), saved.optJSONArray("closed")?.let(::tabsIn).orEmpty())
        } catch (_: JSONException) {
            Tabs()
        }

        private fun toJson(tabs: List<Tab>) = JSONArray(tabs.map { tab ->
            JSONObject().put("id", tab.id).put("url", tab.url).put("title", tab.title).putOpt("state", tab.state).putOpt("opener", tab.openerId).put("desktop", tab.isDesktop)
        })

        private fun tabsIn(saved: JSONArray) = (0 until saved.length()).map(saved::getJSONObject).map { tab ->
            Tab(tab.getLong("id"), tab.getString("url"), tab.optString("title"), if (tab.has("state")) tab.getString("state") else null,
                if (tab.has("opener")) tab.getLong("opener") else null, isDesktop = tab.optBoolean("desktop"))
        }

        private const val MAX_CLOSED = 10
    }
}
