package io.github.andreygladkov.inkbrowser.tabs

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The open tabs in the order they are listed; there is always one, and one of them is the current. */
class Tabs(restored: List<Tab> = emptyList(), currentId: Long? = null) {
    private val tabs = restored.toMutableList()
    private var nextId = (restored.maxOfOrNull { it.id } ?: 0) + 1

    val all: List<Tab> get() = tabs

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

    fun toJson(): String = JSONObject()
        .put("current", current.id)
        .put("tabs", JSONArray(tabs.filterNot { it.isBlank || it.isPrivate || it.isUnnamed }.map { tab ->
            JSONObject().put("id", tab.id).put("url", tab.url).put("title", tab.title).putOpt("state", tab.state).putOpt("opener", tab.openerId).put("desktop", tab.isDesktop)
        }))
        .toString()

    companion object {
        fun fromJson(json: String): Tabs = try {
            val saved = JSONObject(json)
            val tabs = saved.getJSONArray("tabs")
            Tabs((0 until tabs.length()).map(tabs::getJSONObject).map { tab ->
                Tab(tab.getLong("id"), tab.getString("url"), tab.optString("title"), if (tab.has("state")) tab.getString("state") else null,
                    if (tab.has("opener")) tab.getLong("opener") else null, isDesktop = tab.optBoolean("desktop"))
            }, saved.optLong("current"))
        } catch (_: JSONException) {
            Tabs()
        }
    }
}
