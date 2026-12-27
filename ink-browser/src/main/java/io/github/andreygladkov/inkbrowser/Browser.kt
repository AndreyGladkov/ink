package io.github.andreygladkov.inkbrowser

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.util.AtomicFile
import android.widget.Toast
import androidx.core.net.toUri
import io.github.andreygladkov.inkbrowser.downloads.Downloads
import io.github.andreygladkov.inkbrowser.downloads.FileOffer
import io.github.andreygladkov.inkbrowser.places.Places
import io.github.andreygladkov.inkbrowser.prompts.FileRequest
import io.github.andreygladkov.inkbrowser.prompts.PagePrompts
import io.github.andreygladkov.inkbrowser.tabs.Tab
import io.github.andreygladkov.inkbrowser.tabs.Tabs
import org.mozilla.geckoview.GeckoSession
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
        fun onDownloadStarted()
        val activity: Activity
    }

    private val engine by lazy { Engine(context) }
    private val file = AtomicFile(File(context.filesDir, "tabs.json"))
    private val live = LinkedHashMap<Long, LivePage>(0, 0.75f, true)
    private var inkDisplayExtension: WebExtension? = null
    private var isReady = false
    private var wasStopped: Long? = null

    val places = Places(context)
    val inkDisplay = InkDisplay(context)
    val fileRequest = FileRequest(context)
    val location = SiteLocation(context) { url, value -> engine.keepLocationAnswer(url, value) }
    val downloads = Downloads(context)
    val tabs: Tabs = restore()
    var screen: Screen? = null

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

    fun openInNewTab(url: String) {
        if (!tabs.current.isBlank) tabs.openBlank()
        open(url)
    }

    fun openBlank() {
        tabs.openBlank()
        showCurrent()
    }

    fun select(tab: Tab) {
        tabs.select(tab)
        showCurrent()
    }

    fun close(tab: Tab) {
        tabs.close(tab)
        live.remove(tab.id)?.session?.close()
        showCurrent()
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
        engine.web.fetch(WebRequest.Builder(url).referrer(page.tab.url).build()).accept({ response ->
            val body = response?.body
            if (body == null || response.statusCode !in 200..299) onSaveFailed() else save(FileOffer.of(response.uri, response.headers), body)
        }) { onSaveFailed() }
    }

    fun copy(address: String) = context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, address))

    private fun save(offer: FileOffer, body: InputStream) {
        downloads.start(offer, body)
        screen?.onDownloadStarted()
    }

    private fun onSaveFailed() = Toast.makeText(context, R.string.save_failed, Toast.LENGTH_LONG).show()

    fun changeInkDisplay(change: InkDisplay.() -> Unit) {
        inkDisplay.change()
        live.values.toList().forEach { it.link.greetAgain() }
        screen?.onPageChanged()
    }

    /** Links that are no pages, such as mailto: and tel:, belong to other apps, which open only for a tap on the page being read. */
    fun openElsewhere(page: LivePage, url: String, isTapped: Boolean): Boolean {
        val scheme = url.toUri().scheme?.lowercase()
        if (scheme !in OTHER_APPS) return false
        if (!isTapped || page.tab !== tabs.current || screen == null) return true
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        }
        return true
    }

    fun askAndroidForLocation(onAnswer: (Boolean) -> Unit) = location.askAndroid(screen?.activity, onAnswer)

    /** A page already following the phone goes on being told where it is, whatever the engine keeps, until it is loaded again. */
    fun changeLocation(url: String, isAllowed: Boolean, activity: Activity) = location.change(url, isAllowed, activity) {
        if (!isAllowed) live.values.filter { SiteLocation.isSameSite(it.tab.url, url) }.forEach { it.session.reload() }
        screen?.onPageChanged()
    }

    fun onChanged(page: LivePage) {
        if (page.tab === tabs.current) screen?.onPageChanged()
    }

    /** The system took the page's process back or it crashed: a hidden one is opened again when chosen, the shown one on Reload, lest it crash on and on. */
    fun onStopped(page: LivePage) {
        live.remove(page.tab.id)
        page.session.close()
        if (page.tab === tabs.current) wasStopped = page.tab.id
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
        if (isReady && !tab.isBlank && live[tab.id] == null && !isCurrentStopped) bringUp(tab)
        live.forEach { (id, page) -> page.session.setActive(id == tab.id) }
        letGoOfOldest()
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

    private fun letGoOfOldest() {
        val spare = live.values.filter { it.tab !== tabs.current }
        spare.take((live.size - MAX_LIVE).coerceAtLeast(0)).forEach { page ->
            live.remove(page.tab.id)
            page.session.close()
        }
    }

    companion object {
        /** Pages kept in memory; the others are loaded again from what is kept of them. */
        private const val MAX_LIVE = 4
        private val OTHER_APPS = setOf("mailto", "tel", "sms", "smsto", "geo", "tg", "market")

        @Volatile private var shared: Browser? = null

        fun of(context: Context): Browser = shared ?: Browser(context.applicationContext).also { shared = it }
    }
}
