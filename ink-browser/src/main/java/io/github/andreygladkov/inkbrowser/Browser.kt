package io.github.andreygladkov.inkbrowser

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import android.util.AtomicFile
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.inkbrowser.downloads.Downloads
import io.github.andreygladkov.inkbrowser.downloads.FileOffer
import io.github.andreygladkov.inkbrowser.places.Places
import io.github.andreygladkov.inkbrowser.playback.CallService
import io.github.andreygladkov.inkbrowser.playback.Playback
import io.github.andreygladkov.inkbrowser.prompts.FileRequest
import io.github.andreygladkov.inkbrowser.prompts.PagePrompts
import io.github.andreygladkov.inkbrowser.tabs.Tab
import io.github.andreygladkov.inkbrowser.tabs.Tabs
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequest
import org.mozilla.geckoview.WebResponse
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.concurrent.thread

/** The tabs and what is kept of them, one for the process; a screen shows [current] and is told of its changes. */
class Browser private constructor(val context: Context) {
    interface Screen {
        fun onPageChanged()
        fun askToNotify(onAnswered: () -> Unit = {})
        val activity: Activity
    }

    private val startedEngine = lazy { Engine(context, textPercent, blocking) { onAdBlocker?.invoke() } }
    private val engine by startedEngine
    private val main = Handler(Looper.getMainLooper())
    private val file = AtomicFile(File(context.filesDir, "tabs.json"))
    private val live = LinkedHashMap<Long, LivePage>(0, 0.75f, true)
    private var inkDisplayExtension: WebExtension? = null
    private var isReady = false
    private var openAfterClearing: (() -> Unit)? = null
    private var wasStopped: Long? = null

    val places = Places(context)
    val inkDisplay = InkDisplay(context)
    val fileRequest = FileRequest(context)
    val android = AndroidPermissions(context)
    private val location = SiteLocation(context, android) { url, value -> engine.keepLocationAnswer(url, value, isPrivate = false) }
    private var privateLocation = newPrivateLocation()
    val media = MediaAccess(context, android)
    val playback = Playback(context)
    val downloads = Downloads(context)
    val tabs: Tabs = restore()
    var screen: Screen? = null

    var searchEngine: SearchEngine
        get() = context.inkPrefs().getString(PREF_SEARCH, null).let { kept -> SearchEngine.entries.find { it.name == kept } } ?: SearchEngine.DUCKDUCKGO
        set(value) = context.inkPrefs().edit { putString(PREF_SEARCH, value.name) }

    /** How large the sites' text is beside what they ask for. */
    var textPercent: Int
        get() = context.inkPrefs().getInt(PREF_TEXT, TEXT_PERCENTS.first())
        set(value) {
            context.inkPrefs().edit { putInt(PREF_TEXT, value) }
            if (startedEngine.isInitialized()) engine.scaleText(value)
        }

    var blocking: Blocking
        get() = context.inkPrefs().getString(PREF_BLOCKING, null).let { kept -> Blocking.entries.find { it.name == kept } } ?: Blocking.TRACKERS
        set(value) {
            context.inkPrefs().edit { putString(PREF_BLOCKING, value.name) }
            if (startedEngine.isInitialized()) engine.block(value)
        }

    val adBlocker get() = if (startedEngine.isInitialized()) engine.adBlocker.state else AdBlocker.State.OFF
    var onAdBlocker: (() -> Unit)? = null
    val trackerExceptions = TrackerExceptions { site, value -> engine.keepTrackerAnswer(site, value) }

    /** The current tab's page; null while there is nothing to show, or the engine is still to take the extension in. */
    val current: LivePage? get() = live[tabs.current.id]

    /** A page loaded before the extension is in would stay without it, so the pages wait. */
    fun start() = engine.whenInkDisplayIsIn { extension ->
        inkDisplayExtension = extension
        isReady = true
        showCurrent()
    }

    /** The tab keeps the address of the page still in it until another takes its place. */
    fun open(url: String, withoutHttps: String? = null) {
        val tab = tabs.current
        if (isClearing && !tab.isBlank) {
            openAfterClearing = { if (tab === tabs.current) open(url, withoutHttps) }
            return
        }
        wasStopped = null
        tab.withoutHttps = withoutHttps
        if (current?.hasPage != true) {
            tab.url = url
            tab.title = ""
        }
        if (current == null) {
            tab.state = null
            showCurrent()
        } else current?.session?.loadUri(url)
        screen?.onPageChanged()
    }

    fun openInNewTab(url: String, isPrivate: Boolean = tabs.current.isPrivate) {
        tabs.openBlank(isPrivate)
        open(url)
    }

    fun openBlank(isPrivate: Boolean = false) {
        tabs.openBlank(isPrivate)
        showCurrent()
    }

    fun select(tab: Tab) {
        tabs.select(tab)
        showCurrent()
    }

    fun close(tab: Tab) {
        tabs.close(tab)
        live.remove(tab.id)?.session?.close()
        if (tab.isPrivate && tabs.all.none { it.isPrivate && !it.isBlank }) privateLocation = newPrivateLocation()
        showCurrent()
    }

    /** Closes a tab the reader is done with, which can still be brought back. */
    fun putAway(tab: Tab) {
        tabs.keepClosed(tab)
        close(tab)
    }

    fun reopen(closed: Tab) {
        tabs.reopen(closed)
        showCurrent()
    }

    fun clearHistory() {
        places.clearHistory()
        tabs.forgetClosed()
    }

    fun removeVisit(url: String) {
        places.removeVisit(url)
        tabs.forgetClosed { it.url == url }
    }

    fun reload() {
        val page = current
        if (page != null) page.reload()
        else {
            wasStopped = null
            showCurrent()
        }
    }

    /** A tab opened for a page that was not waited for has nothing to show. */
    fun stop() {
        val page = current ?: return
        if (page.isEmpty && page.tab.openerId?.let(tabs::find) != null) close(page.tab) else page.stop()
    }

    /** False when there is nothing before this page, not even the tab it was opened from. */
    fun goBack(): Boolean {
        if (isClearing) return true
        val tab = tabs.current
        val page = current
        if (page != null && page.hasPage && page.opening.isAwaited) page.stop()
        else if (page?.returnFromFailure() == true) return true
        else if (page?.canGoBack == true) page.session.goBack()
        else if (tab.openerId?.let(tabs::find) != null) close(tab)
        else return false
        return true
    }

    fun openedBy(opener: Tab, url: String): GeckoSession {
        val page = connected(tabs.openFrom(opener, url))
        screen?.onPageChanged()
        return page.session
    }

    fun openFrom(page: LivePage, url: String) {
        tabs.openFrom(page.tab, url)
        showCurrent()
    }

    /** A tab opened only to give a file has nothing to show after it. */
    fun offer(page: LivePage, response: WebResponse) {
        val body = response.body ?: return onSaveFailed()
        val offer = FileOffer.of(response.uri, response.headers)
        val size = offer.size?.let { Formatter.formatShortFileSize(context, it) }
        page.prompts.askToSave(InkDisplay.hostOf(response.uri), offer.name, size) { answer ->
            if (answer == PagePrompts.SaveAnswer.SAVE) save(offer, body) else thread { runCatching { body.close() } }
            if (answer != PagePrompts.SaveAnswer.DROPPED && page.isEmpty) close(page.tab)
        }
    }

    fun saveImage(page: LivePage, url: String) {
        engine.web.fetch(WebRequest.Builder(url).referrer(page.tab.url).build(), if (page.tab.isPrivate) GeckoWebExecutor.FETCH_FLAGS_PRIVATE else GeckoWebExecutor.FETCH_FLAGS_NONE).accept({ response ->
            val body = response?.body
            if (body == null || response.statusCode !in 200..299) onSaveFailed() else save(FileOffer.of(response.uri, response.headers), body)
        }) { onSaveFailed() }
    }

    fun copy(address: String) = context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, address))

    private fun save(offer: FileOffer, body: InputStream) {
        downloads.start(offer, body)
        screen?.askToNotify()
    }

    private fun onSaveFailed() = Toast.makeText(context, R.string.save_failed, Toast.LENGTH_LONG).show()

    fun changeInkDisplay(change: InkDisplay.() -> Unit) {
        inkDisplay.change()
        live.values.toList().forEach { it.link.greetAgain() }
        screen?.onPageChanged()
    }

    /** Links that are no pages, such as mailto: and intent:, belong to other apps, which open only for a tap on the page being read. */
    fun openElsewhere(page: LivePage, url: String, isTapped: Boolean): Boolean {
        if (!AppLink.isForApps(url)) return false
        val link = AppLink.of(url, context.packageName)
        val canLeave = isTapped && page.tab === tabs.current && screen != null
        if (canLeave && link.intent?.let(::start) == true) {
            leaveEmpty(page)
            return true
        }
        val instead = link.webInstead
        if (instead != null) main.post {
            if (live[page.tab.id] !== page || instead == page.tab.url || page.fallBack(instead)) return@post
            if (canLeave) Toast.makeText(context, R.string.prompt_no_app, Toast.LENGTH_LONG).show()
            leaveEmpty(page)
        }
        else if (canLeave && link.instead?.let { start(Intent(Intent.ACTION_VIEW, it.toUri())) } != true) Toast.makeText(context, R.string.prompt_no_app, Toast.LENGTH_LONG).show()
        if (instead == null) leaveEmpty(page)
        return true
    }

    /** A tab opened only to lead to another app has nothing to show after it. */
    private fun leaveEmpty(page: LivePage) = main.post { if (page.isEmpty && page.tab.openerId?.let(tabs::find) != null) close(page.tab) }

    /** The site makes up the intent, and Android has many ways to turn one down. */
    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: RuntimeException) {
        false
    }

    private fun newPrivateLocation() = SiteLocation(context, android) { url, value -> engine.keepLocationAnswer(url, value, isPrivate = true) }

    /** What a site was answered in a private tab is forgotten with the last of them. */
    fun locationOf(tab: Tab) = if (tab.isPrivate) privateLocation else location

    fun askAndroidForLocation(tab: Tab, onAnswer: (Boolean) -> Unit) = locationOf(tab).askAndroid(screen?.activity, onAnswer)

    /** GeckoView 162 brings this through the page last opened and not the one that asks, so whose it is cannot be told here; the site's own question comes from the right one. */
    fun askAndroidForMedia(permissions: List<String>, onAnswer: (Boolean) -> Unit) = media.ask(screen?.activity, permissions, onAnswer)

    /** Whether a page out of sight has the camera or the microphone on. */
    val isRecordingElsewhere get() = live.values.any { it.isRecording && it.tab !== tabs.current }

    /** Not by the tab's id, as that would count as a use of its page. */
    private fun pageOf(tab: Tab) = live.values.find { it.tab === tab }

    fun isRecording(tab: Tab) = pageOf(tab)?.isRecording == true

    fun isPlaying(tab: Tab) = pageOf(tab)?.isPlaying == true

    val hasCameraOn get() = live.values.any { it.hasCameraOn }
    val hasMicrophoneOn get() = live.values.any { it.hasMicrophoneOn }
    var onRecording: (() -> Unit)? = null

    /** The pages in a call are closed, as a site cannot be made to let go of the camera otherwise; they load again when looked at. */
    fun stopRecording() {
        live.values.filter { it.isRecording }.forEach {
            live.remove(it.tab.id)
            it.session.close()
        }
        onRecordingChanged()
        if (screen != null) showCurrent() else onSoundChanged()
    }

    /** Android lets only a service begun while the app is on the screen go on hearing and seeing after it left. */
    fun onRecordingChanged() {
        onRecording?.invoke()
        if (hasCameraOn || hasMicrophoneOn) screen?.let {
            CallService.start(context)
            it.askToNotify(::showCallAgain)
        }
        screen?.onPageChanged()
    }

    /** Android does not bring out by itself a notification that was shown before it was allowed. */
    private fun showCallAgain() {
        if (screen != null && (hasCameraOn || hasMicrophoneOn)) CallService.start(context)
    }

    fun onSoundChanged() = playback.follow(live.values.lastOrNull { it.isPlaying }?.sound) { gone -> live.values.none { it.sound === gone } }

    fun changeDesktop() {
        current?.changeDesktop()
        screen?.onPageChanged()
    }

    /** A page already following the phone goes on being told where it is, whatever the engine keeps, until it is loaded again. */
    fun changeLocation(tab: Tab, isAllowed: Boolean, activity: Activity) = locationOf(tab).change(tab.url, isAllowed, activity) {
        if (!isAllowed) live.values.filter { it.tab.isPrivate == tab.isPrivate && SiteLocation.isSameSite(it.tab.url, tab.url) }.forEach { it.session.reload() }
        screen?.onPageChanged()
    }

    /** Null while nothing is being cleared. */
    private var onCleared: MutableList<(Boolean) -> Unit>? = null
    val isClearing get() = onCleared != null

    /** One clearing at a time: asked for again, it tells its end to both. The pages are let go of first, as an open one would write back what it still remembers. */
    fun clearSiteData(onDone: (Boolean) -> Unit) {
        onCleared?.let { return it.plusAssign(onDone) }
        onCleared = mutableListOf(onDone)
        live.values.forEach { it.session.flushSessionState() }
        main.postDelayed(::clearWithoutPages, FLUSH_MS)
    }

    private fun clearWithoutPages() {
        live.values.forEach { it.session.close() }
        live.clear()
        onSoundChanged()
        screen?.onPageChanged()
        engine.clearSiteData().accept({ finishClearing(true) }) { finishClearing(false) }
    }

    private fun finishClearing(isCleared: Boolean) {
        val told = onCleared.orEmpty()
        val awaited = openAfterClearing
        onCleared = null
        openAfterClearing = null
        showCurrent()
        awaited?.invoke()
        told.forEach { it(isCleared) }
    }

    fun share(tab: Tab, text: String, title: String?): Boolean {
        if (tab !== tabs.current || screen == null) return false
        Sharing.send(context, text, title)
        return true
    }

    fun later(run: () -> Unit) = main.post(run)

    fun onChanged(page: LivePage) {
        if (page.tab === tabs.current) screen?.onPageChanged()
    }

    /** The system took the page's process back or it crashed: a hidden one is opened again when chosen, the shown one on Reload, lest it crash on and on. */
    fun onStopped(page: LivePage) {
        live.remove(page.tab.id)
        page.session.close()
        if (page.tab === tabs.current) wasStopped = page.tab.id
        onSoundChanged()
        onRecording?.invoke()
        screen?.onPageChanged()
    }

    val isCurrentStopped get() = wasStopped == tabs.current.id

    fun save() {
        val out = try {
            file.startWrite()
        } catch (_: IOException) {
            return
        }
        try {
            out.write(tabs.toJson().toByteArray())
            file.finishWrite(out)
        } catch (_: IOException) {
            file.failWrite(out)
        }
    }

    private fun restore(): Tabs = try {
        Tabs.fromJson(String(file.readFully()))
    } catch (_: IOException) {
        Tabs()
    }

    private fun showCurrent() {
        val tab = tabs.current
        if (isReady && !isClearing && !tab.isBlank && live[tab.id] == null && !isCurrentStopped) bringUp(tab)
        live.forEach { (id, page) -> page.session.setActive(id == tab.id) }
        letGoOfOldest()
        onSoundChanged()
        onRecording?.invoke()
        screen?.onPageChanged()
    }

    private fun bringUp(tab: Tab) {
        val session = connected(tab).session
        session.open(engine.runtime)
        live[tab.id]?.showKept()
    }

    private fun connected(tab: Tab) = LivePage(tab, this).also { page ->
        inkDisplayExtension?.let { page.session.webExtensionController.setMessageDelegate(it, page.link, PageLink.NATIVE_APP) }
        live[tab.id] = page
    }

    /** A private page stays, as the engine forgets all that private pages keep once the last of them is closed, and so does one that plays or is in a call. */
    private fun letGoOfOldest() {
        val ordinary = live.values.filterNot { it.tab.isPrivate }
        val spare = ordinary.filter { it.tab !== tabs.current && !it.isPlaying && !it.isRecording }
        spare.take((ordinary.size - MAX_LIVE).coerceAtLeast(0)).forEach { page ->
            live.remove(page.tab.id)
            page.session.close()
        }
    }

    companion object {
        /** Pages kept in memory; the others are loaded again from what is kept of them. */
        private const val MAX_LIVE = 4
        /** Time for the engine to tell the pages' last state, of whose end it says nothing. */
        private const val FLUSH_MS = 500L
        private const val PREF_SEARCH = "search_engine"
        private const val PREF_BLOCKING = "blocking"
        private const val PREF_TEXT = "site_text_percent"
        val TEXT_PERCENTS = listOf(100, 115, 130, 150, 175)

        @Volatile private var shared: Browser? = null

        fun of(context: Context): Browser = shared ?: Browser(context.applicationContext).also { shared = it }
    }
}
