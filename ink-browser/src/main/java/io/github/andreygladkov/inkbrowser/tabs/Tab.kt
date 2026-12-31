package io.github.andreygladkov.inkbrowser.tabs

/** An open page, of which nothing is kept when [isPrivate]; one without a [url] waits for an address. [state] is the engine's own record of it: its way back and place. */
class Tab(val id: Long, var url: String = "", var title: String = "", var state: String? = null, val openerId: Long? = null, val isPrivate: Boolean = false, var isDesktop: Boolean = false) {
    /** Where to look for the site just typed if it does not answer over https; dropped once any page opens. */
    var withoutHttps: String? = null

    val isBlank get() = url.isEmpty()

    /** A window a page opened with no address of its own, to write into it. */
    val isUnnamed get() = url == UNNAMED

    /** Whether it is there again after the app was closed. */
    val isKept get() = !isBlank && !isPrivate && !isUnnamed

    val name get() = title.ifBlank { url }

    companion object {
        const val UNNAMED = "about:blank"
    }
}
