package io.github.andreygladkov.inkbrowser.tabs

/** An open page; one without a [url] waits for an address. [state] is the engine's own record of it: its way back and place. */
class Tab(val id: Long, var url: String = "", var title: String = "", var state: String? = null, val openerId: Long? = null) {
    /** Where to look for the site just typed if it does not answer over https; dropped once any page opens. */
    var withoutHttps: String? = null

    val isBlank get() = url.isEmpty()

    val name get() = title.ifBlank { url }
}
