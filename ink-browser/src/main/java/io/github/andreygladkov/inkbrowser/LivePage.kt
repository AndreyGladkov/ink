package io.github.andreygladkov.inkbrowser

import io.github.andreygladkov.inkbrowser.prompts.PagePrompts
import io.github.andreygladkov.inkbrowser.tabs.Tab
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.FinderResult
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/** The engine's side of a [tab] while its page is kept in memory. */
class LivePage(val tab: Tab, private val browser: Browser) {
    val session = GeckoSession()
    val link = PageLink(browser.inkDisplay::message) {
        position = it
        browser.onChanged(this)
    }
    val prompts = PagePrompts(browser.context, { tab.url }) { browser.onChanged(this) }
    var position: PagePosition? = null
        private set
    /** Whether anything was opened here yet. */
    var hasPage = false
        private set

    private val wasKept = tab.state != null

    /** A tab that never showed anything, not even before the app was started anew. */
    val isEmpty get() = !hasPage && !wasKept
    val opening = Opening()

    /** Nothing can be turned behind the words on why a page did not open. */
    val turnable get() = position.takeIf { opening.failure == null }

    /** Not while another page is on its way, as the matches would be gone with this one. */
    val canBeSearched get() = hasPage && opening.failure == null && !opening.isAwaited

    /** Whether the page before a failed one is already being brought back, lest without a network Back does so forever. */
    private var isReturning = false
    var isLoading = false
        private set
    var canGoBack = false
        private set
    var canGoForward = false
        private set

    init {
        session.navigationDelegate = Navigation()
        session.progressDelegate = Progress()
        session.historyDelegate = History()
        session.contentDelegate = Content()
        session.promptDelegate = prompts
        session.permissionDelegate = PagePermissions(browser.location, prompts, browser::askAndroidForLocation) { browser.onChanged(this) }
    }

    private inner class Navigation : GeckoSession.NavigationDelegate {
        override fun onLocationChange(session: GeckoSession, url: String?, permissions: List<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
            if (url == null || url == BLANK) return
            browser.location.onSiteOpened(permissions)
            val isAwaited = opening.isAwaited
            if (opening.arrive(url, tab.url.takeIf { hasPage })) {
                if (isAwaited && url.substringBefore('#') != tab.url.substringBefore('#')) tab.title = ""
                tab.withoutHttps = null
                isReturning = false
            }
            tab.url = url
            hasPage = true
            nameVisit(url)
            browser.onChanged(this@LivePage)
        }

        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            this@LivePage.canGoBack = canGoBack
            browser.onChanged(this@LivePage)
        }

        override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
            this@LivePage.canGoForward = canGoForward
            browser.onChanged(this@LivePage)
        }

        override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny>? =
            if (browser.openElsewhere(this@LivePage, request.uri, request.hasUserGesture)) GeckoResult.deny() else null

        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> = GeckoResult.fromValue(browser.openedBy(tab, uri))

        override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
            val plain = tab.withoutHttps
            tab.withoutHttps = null
            val instead = opening.fail(uri ?: opening.url ?: tab.url, error.code, plain)
            if (instead != null) session.loadUri(instead) else browser.onChanged(this@LivePage)
            return null
        }
    }

    private inner class Progress : GeckoSession.ProgressDelegate {
        override fun onPageStart(session: GeckoSession, url: String) {
            isLoading = true
            opening.begin(url)
            session.flushSessionState()
            prompts.onNewPage()
            browser.onChanged(this@LivePage)
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            isLoading = false
            opening.end()
            browser.onChanged(this@LivePage)
        }

        override fun onSessionStateChange(session: GeckoSession, state: GeckoSession.SessionState) {
            if (hasPage) tab.state = state.toString()
        }
    }

    private inner class History : GeckoSession.HistoryDelegate {
        override fun onVisited(session: GeckoSession, url: String, lastVisitedURL: String?, flags: Int): GeckoResult<Boolean>? {
            val isPage = flags and GeckoSession.HistoryDelegate.VISIT_TOP_LEVEL != 0
            if (isPage && flags and LEFT_OUT == 0 && InkDisplay.siteOf(url) != null) {
                browser.places.visit(url, System.currentTimeMillis())
                nameVisit(url)
            }
            return null
        }
    }

    private inner class Content : GeckoSession.ContentDelegate {
        override fun onTitleChange(session: GeckoSession, title: String?) {
            tab.title = title.orEmpty()
            browser.places.name(tab.url, tab.title)
            browser.onChanged(this@LivePage)
        }

        override fun onFirstContentfulPaint(session: GeckoSession) {
            if (opening.isAwaited) return
            opening.end()
            browser.onChanged(this@LivePage)
        }

        override fun onExternalResponse(session: GeckoSession, response: WebResponse) = browser.offer(this@LivePage, response)

        override fun onContextMenu(session: GeckoSession, screenX: Int, screenY: Int, element: GeckoSession.ContentDelegate.ContextElement) {
            val link = element.linkUri?.takeIf { InkDisplay.siteOf(it) != null }
            val image = element.srcUri?.takeIf { element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE && InkDisplay.siteOf(it) != null }
            val address = link ?: image ?: return
            prompts.askToChoose(address.take(SHOWN_ADDRESS), listOfNotNull(
                link?.let { R.string.link_open to { browser.openFrom(this@LivePage, it) } },
                R.string.link_copy to { browser.copy(address) },
                image?.let { R.string.image_open to { browser.openFrom(this@LivePage, it) } },
                image?.let { R.string.image_save to { browser.saveImage(this@LivePage, it) } },
            ))
        }

        override fun onCloseRequest(session: GeckoSession) = browser.close(tab)

        override fun onCrash(session: GeckoSession) = browser.onStopped(this@LivePage)

        override fun onKill(session: GeckoSession) = browser.onStopped(this@LivePage)
    }

    val words = object : FindBar.Words {
        override fun find(words: String, isBackwards: Boolean, onFound: (FindBar.Matches) -> Unit) {
            session.finder.displayFlags = GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
            session.finder.find(words, if (isBackwards) GeckoSession.FINDER_FIND_BACKWARDS else 0).accept { found -> found?.let { onFound(matches(it)) } }
        }

        override fun clear() = session.finder.clear()
    }

    /** The engine adds up the counts of the page's frames, where one with too many matches to count goes for -1. */
    private fun matches(found: FinderResult) = FindBar.Matches(found.current, when {
        !found.found -> 0
        found.total < found.current.coerceAtLeast(1) -> -1
        else -> found.total
    })

    fun stop() {
        session.stop()
        opening.stop(leftWithout = tab.url.takeIf { !hasPage })
        tab.withoutHttps = null
        browser.onChanged(this)
    }

    fun reload() {
        val failed = opening.failure
        tab.withoutHttps = failed?.withoutHttps
        when {
            !hasPage && (failed == null || failed.url == tab.url) -> showKept()
            failed != null -> session.loadUri(failed.url)
            else -> session.reload()
        }
    }

    fun showKept() {
        val state = tab.state?.let(GeckoSession.SessionState::fromString)
        if (state != null && state.isNotEmpty()) session.restoreState(state) else session.loadUri(tab.url)
    }

    /**
     * Back from a page that did not open. GeckoView leaves it out of the history, so its own way back would skip the page before it.
     * The engine tells its state only now and then, so what is kept may be of an older page than the last one read.
     */
    fun returnFromFailure(): Boolean {
        val failed = opening.failure ?: return false
        if (!hasPage || isReturning || failed.url == tab.url) return false
        isReturning = true
        val state = tab.state?.let(GeckoSession.SessionState::fromString)
        if (state?.getOrNull(state.currentIndex)?.uri == tab.url) showKept() else session.loadUri(tab.url)
        return true
    }

    /** A page that changes its own address keeps its title, of which the engine tells only once. */
    private fun nameVisit(url: String) {
        if (url == tab.url && tab.title.isNotEmpty()) browser.places.name(url, tab.title)
    }

    private companion object {
        const val SHOWN_ADDRESS = 120
        const val BLANK = "about:blank"
        const val LEFT_OUT = GeckoSession.HistoryDelegate.VISIT_REDIRECT_SOURCE or GeckoSession.HistoryDelegate.VISIT_REDIRECT_SOURCE_PERMANENT or
            GeckoSession.HistoryDelegate.VISIT_UNRECOVERABLE_ERROR
    }
}
