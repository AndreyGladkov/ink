package io.github.andreygladkov.inkbrowser

import io.github.andreygladkov.inkbrowser.playback.Playback
import io.github.andreygladkov.inkbrowser.prompts.PagePrompts
import io.github.andreygladkov.inkbrowser.tabs.Tab
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.FinderResult
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/** The engine's side of a [tab] while its page is kept in memory. */
class LivePage(val tab: Tab, private val browser: Browser) {
    val session = GeckoSession(GeckoSessionSettings.Builder().usePrivateMode(tab.isPrivate).useTrackingProtection(true).build())
    private val location = browser.locationOf(tab)
    val link = PageLink(browser.inkDisplay::message) {
        position = it
        browser.onChanged(this)
    }
    val prompts = PagePrompts(browser.context, { tab.url }, { text, title -> browser.share(tab, text, title) }) { browser.onChanged(this) }
    var position: PagePosition? = null
        private set
    /** The engine's record of whether trackers are let through on the site shown. */
    var trackers: ContentPermission? = null
        private set
    private var brokenHost: String? = null
    val isInsecure get() = Address.isInsecure(tab.url, brokenHost)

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
        session.mediaSessionDelegate = Media()
        session.mediaDelegate = Recording()
        followDesktop()
        session.promptDelegate = prompts
        session.permissionDelegate = PagePermissions(location, prompts, { browser.askAndroidForLocation(tab, it) }, browser::askAndroidForMedia) { browser.onChanged(this) }
    }

    var isFullScreen = false
        private set
    var isPlaying = false
        private set
    var hasCameraOn = false
        private set
    var hasMicrophoneOn = false
        private set
    val isRecording get() = hasCameraOn || hasMicrophoneOn
    private var mediaSession: MediaSession? = null

    /** What the lock screen tells of this page, which is nothing of its own when it is private. */
    val sound = object : Playback.Source {
        override val title get() = if (tab.isPrivate) browser.context.getString(R.string.tab_private) else tab.name
        override val site get() = if (tab.isPrivate) null else InkDisplay.hostOf(tab.url)

        override fun play() {
            mediaSession?.play()
        }

        override fun pause() {
            mediaSession?.pause()
        }
    }

    /** Whether what fills the screen is wider than tall; null when it is no video. */
    var isWide: Boolean? = null
        private set

    private fun followDesktop() {
        session.settings.userAgentMode = if (tab.isDesktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        session.settings.viewportMode = if (tab.isDesktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
    }

    fun changeDesktop() {
        tab.isDesktop = !tab.isDesktop
        followDesktop()
        val failed = opening.failure?.url
        val shown = failed ?: tab.url
        val address = when {
            tab.isDesktop -> Address.ofDesktop(shown)
            failed == Address.ofDesktop(tab.url) -> tab.url
            else -> shown
        }
        if (address != shown) session.loadUri(address) else reload()
    }

    /** Whether the reader's tap or typed address led here, also through other addresses on the way; the engine tells it only of the first. */
    private var wasTapped = tab.openerId != null
    private var isFallingBack = false
    private var hasFallenBack = false

    private class Left(val url: String, val state: String?)

    /** The page a link led from to an app. When the way there went through another address, the engine shows that one, empty, in place of the page. */
    private var left: Left? = null
    private var isLeftBlank = false

    private fun comeBack() {
        val before = left ?: return
        left = null
        tab.url = before.url
        tab.state = before.state
        showKept()
    }

    private fun begin(request: GeckoSession.NavigationDelegate.LoadRequest) {
        val isOwn = isFallingBack && request.isDirectNavigation
        isLeftBlank = false
        isFallingBack = false
        if (isOwn) return
        val isReaders = request.hasUserGesture || request.isDirectNavigation
        if (isReaders) hasFallenBack = false
        wasTapped = isReaders || isEmpty && wasTapped
    }

    /** Opens the page a site gives in place of a missing app. Once for a tap, as that page may lead to the same app again and so on without end. */
    fun fallBack(url: String): Boolean {
        if (hasFallenBack) return false
        hasFallenBack = true
        isFallingBack = true
        session.loadUri(url)
        return true
    }

    private inner class Navigation : GeckoSession.NavigationDelegate {
        override fun onLocationChange(session: GeckoSession, url: String?, permissions: List<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
            if (url == null || url == Tab.UNNAMED) return
            if (isLeftBlank) {
                isLeftBlank = false
                if (!isFallingBack) browser.later { comeBack() }
                return
            }
            location.onSiteOpened(permissions)
            trackers = permissions.find { it.permission == GeckoSession.PermissionDelegate.PERMISSION_TRACKING }
            val isAwaited = opening.isAwaited
            if (opening.arrive(url, tab.url.takeIf { hasPage })) {
                if (isAwaited && url.substringBefore('#') != tab.url.substringBefore('#')) tab.title = ""
                tab.withoutHttps = null
                isReturning = false
            }
            tab.url = url
            hasPage = true
            nameVisit(url)
            left = null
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

        override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny>? {
            if (!request.isRedirect) begin(request)
            if (!browser.openElsewhere(this@LivePage, request.uri, wasTapped)) return null
            if (request.isRedirect && hasPage && left == null) left = Left(tab.url, tab.state)
            isLeftBlank = request.isRedirect && hasPage
            return GeckoResult.deny()
        }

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

        override fun onSecurityChange(session: GeckoSession, securityInfo: GeckoSession.ProgressDelegate.SecurityInformation) {
            brokenHost = securityInfo.host.takeUnless { securityInfo.isSecure }
            browser.onChanged(this@LivePage)
        }

        override fun onSessionStateChange(session: GeckoSession, state: GeckoSession.SessionState) {
            if (hasPage) tab.state = state.toString()
        }
    }

    private inner class History : GeckoSession.HistoryDelegate {
        override fun onVisited(session: GeckoSession, url: String, lastVisitedURL: String?, flags: Int): GeckoResult<Boolean>? {
            if (tab.isPrivate) return null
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
            tab.title = title.orEmpty().take(LONGEST_TITLE)
            if (!tab.isPrivate) browser.places.name(tab.url, tab.title)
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

        override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            isFullScreen = fullScreen
            if (!fullScreen) isWide = null
            browser.onChanged(this@LivePage)
        }

        override fun onCloseRequest(session: GeckoSession) = browser.close(tab)

        override fun onCrash(session: GeckoSession) = browser.onStopped(this@LivePage)

        override fun onKill(session: GeckoSession) = browser.onStopped(this@LivePage)
    }

    private inner class Media : MediaSession.Delegate {
        override fun onPlay(session: GeckoSession, mediaSession: MediaSession) {
            this@LivePage.mediaSession = mediaSession
            follow(isPlaying = true)
        }

        override fun onPause(session: GeckoSession, mediaSession: MediaSession) = follow(isPlaying = false)

        override fun onStop(session: GeckoSession, mediaSession: MediaSession) = follow(isPlaying = false)

        override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) = follow(isPlaying = false)

        override fun onFullscreen(session: GeckoSession, mediaSession: MediaSession, enabled: Boolean, meta: MediaSession.ElementMetadata?) {
            isWide = meta?.takeIf { enabled && it.width > 0 && it.height > 0 }?.let { it.width > it.height }
            browser.onChanged(this@LivePage)
        }

        private fun follow(isPlaying: Boolean) {
            this@LivePage.isPlaying = isPlaying
            link.tellSounding(isPlaying)
            browser.onSoundChanged()
            if (isFullScreen) browser.onChanged(this@LivePage)
        }
    }

    private inner class Recording : GeckoSession.MediaDelegate {
        override fun onRecordingStatusChanged(session: GeckoSession, devices: Array<out GeckoSession.MediaDelegate.RecordingDevice>) {
            val used = devices.filter { it.status == GeckoSession.MediaDelegate.RecordingDevice.Status.RECORDING }.map { it.type }
            hasCameraOn = GeckoSession.MediaDelegate.RecordingDevice.Type.CAMERA in used
            hasMicrophoneOn = GeckoSession.MediaDelegate.RecordingDevice.Type.MICROPHONE in used
            browser.onRecordingChanged()
        }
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

    /** The engine tells its state only now and then, so what is kept may be of an older page than the last one read. */
    fun showKept() {
        val state = tab.state?.let(GeckoSession.SessionState::fromString)
        if (state?.getOrNull(state.currentIndex)?.uri == tab.url) session.restoreState(state) else session.loadUri(tab.url)
    }

    /** Back from a page that did not open. GeckoView leaves it out of the history, so its own way back would skip the page before it. */
    fun returnFromFailure(): Boolean {
        val failed = opening.failure ?: return false
        if (!hasPage || isReturning || failed.url == tab.url) return false
        isReturning = true
        showKept()
        return true
    }

    /** A page that changes its own address keeps its title, of which the engine tells only once. */
    private fun nameVisit(url: String) {
        if (!tab.isPrivate && url == tab.url && tab.title.isNotEmpty()) browser.places.name(url, tab.title)
    }

    private companion object {
        const val SHOWN_ADDRESS = 120
        const val LONGEST_TITLE = 500
        const val LEFT_OUT = GeckoSession.HistoryDelegate.VISIT_REDIRECT_SOURCE or GeckoSession.HistoryDelegate.VISIT_REDIRECT_SOURCE_PERMANENT or
            GeckoSession.HistoryDelegate.VISIT_UNRECOVERABLE_ERROR
    }
}
