package io.github.andreygladkov.inkbrowser.places

import android.os.Bundle
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkTab
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkbrowser.Browser
import io.github.andreygladkov.inkbrowser.InkDisplay
import io.github.andreygladkov.inkbrowser.R
import io.github.andreygladkov.inkbrowser.hideFromRecents
import io.github.andreygladkov.inkbrowser.tabs.Tab
import io.github.andreygladkov.ink.R as InkR

/** The open tabs, the bookmarks and the history. */
class LibraryActivity : InkPagedActivity() {
    enum class Kind(override val title: Int, override val icon: Int) : InkTab {
        TABS(R.string.tabs, R.drawable.ic_tabs),
        BOOKMARKS(R.string.bookmarks, R.drawable.ic_bookmark),
        HISTORY(R.string.history, R.drawable.ic_history),
        DOWNLOADS(R.string.downloads, R.drawable.ic_download),
    }

    private val browser by lazy { Browser.of(this) }
    private var kind = Kind.TABS

    override fun onCreate(savedInstanceState: Bundle?) {
        savedInstanceState?.getString(STATE_KIND)?.let { kind = Kind.valueOf(it) }
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_KIND, kind.name)
    }

    private val onDownload: () -> Unit = { if (kind == Kind.DOWNLOADS) rebuild() }

    override fun onStart() {
        super.onStart()
        hideFromRecents(browser.tabs.all.any { it.isPrivate })
        browser.downloads.listen(onDownload)
        onDownload()
    }

    override fun onStop() {
        super.onStop()
        browser.downloads.stopListening(onDownload)
        browser.save()
    }

    private val mainAction by lazy { InkActionMenu(this) }
    private val secondaryAction by lazy { InkActionMenu(this) }

    override fun startAction(): View = mainAction

    override fun endAction(): View = secondaryAction

    override fun bottomBar(): View = InkTabBar(this, Kind.entries, inkPrefs().getBoolean(InkTabBar.PREF_LABELS, InkTabBar.LABELS_BY_DEFAULT), onSelect = { chosen ->
        if (chosen != kind) {
            kind = chosen
            rebuildFromTop()
        }
    }, floating = true).apply { select(kind) }

    private fun showActions() {
        val isHistory = kind == Kind.HISTORY
        mainAction.actions = listOf(if (isHistory) clearHistory() else newTab(R.drawable.ic_add, R.string.tab_new, isPrivate = false))
        mainAction.visibility = if (isHistory && browser.places.history().isEmpty()) View.INVISIBLE else View.VISIBLE
        secondaryAction.actions = listOf(
            if (kind == Kind.TABS) newTab(R.drawable.ic_private, R.string.tab_new_private, isPrivate = true)
            else InkAction(InkR.drawable.ic_arrow_back, getString(InkR.string.back), onClick = ::finish),
        )
    }

    private fun newTab(icon: Int, label: Int, isPrivate: Boolean) = InkAction(icon, getString(label)) {
        browser.openBlank(isPrivate = isPrivate)
        finish()
    }

    private fun clearHistory() = InkAction(InkR.drawable.ic_delete, getString(R.string.history_clear), getString(R.string.history_clear_confirm)) {
        browser.clearHistory()
        rebuildFromTop()
    }

    override fun InkPagedItems.build() {
        showActions()
        when (kind) {
            Kind.TABS -> addTabs()
            Kind.BOOKMARKS -> addPlaces(browser.places.bookmarks(), R.string.bookmarks_empty, R.string.bookmark_remove, browser.places::removeBookmark)
            Kind.HISTORY -> addPlaces(browser.places.history(), R.string.history_empty, R.string.history_remove, browser::removeVisit)
            Kind.DOWNLOADS -> addDownloads()
        }
    }

    private fun InkPagedItems.addTabs() {
        val tabs = browser.tabs.all.filterNot { it.isBlank }
        if (tabs.isEmpty()) hint(R.string.tabs_empty)
        tabs.forEach { tab ->
            item {
                row(tab.name, tab.url, R.string.tab_close, note = noteOn(tab), isChosen = tab === browser.tabs.current, onOpen = { browser.select(tab) }) { browser.putAway(tab) }
            }
        }
        addClosed(browser.tabs.closed)
    }

    private fun InkPagedItems.addClosed(tabs: List<Tab>) {
        if (tabs.isEmpty()) return
        section(getString(R.string.tabs_closed))
        tabs.forEach { tab ->
            item { row(tab.name, tab.url, R.string.tabs_closed_forget, isChosen = false, onOpen = { browser.reopen(tab) }) { browser.tabs.forgetClosed { it === tab } } }
        }
    }

    private fun noteOn(tab: Tab) = listOfNotNull(
        getString(R.string.tab_private).takeIf { tab.isPrivate },
        getString(R.string.tab_recording).takeIf { browser.isRecording(tab) },
        getString(R.string.tab_playing).takeIf { browser.isPlaying(tab) },
    ).joinToString(" · ").ifEmpty { null }

    private fun InkPagedItems.addPlaces(places: List<Place>, empty: Int, remove: Int, onRemove: (String) -> Unit) {
        if (places.isEmpty()) return hint(empty)
        places.forEach { place ->
            item { row(place.title.ifBlank { place.url }, place.url, remove, isChosen = false, onOpen = { browser.openInNewTab(place.url) }) { onRemove(place.url) } }
        }
    }

    private fun InkPagedItems.addDownloads() {
        val downloads = browser.downloads
        val saved = downloads.saved()
        if (downloads.running.isEmpty() && saved.isEmpty()) return hint(R.string.downloads_empty)
        downloads.running.forEach { running ->
            item { removable(PageNameView(this@LibraryActivity, running.offer.name, running.percent?.let { "$it %" } ?: getString(R.string.loading)), InkR.string.editor_cancel) { downloads.cancel(running) } }
        }
        saved.forEach { file ->
            item {
                PageNameView(this@LibraryActivity, file.name, Formatter.formatShortFileSize(this@LibraryActivity, file.size)).apply { setOnClickListener { downloads.open(file.uri, file.type) } }
            }
        }
    }

    private fun InkPagedItems.hint(text: Int) = item { InkSettings.hint(this@LibraryActivity, getString(text)) }

    private fun row(title: String, url: String, remove: Int, isChosen: Boolean, note: String? = null, onOpen: () -> Unit, onRemove: () -> Unit) =
        removable(PageNameView(this, title, listOfNotNull(note, InkDisplay.hostOf(url) ?: url).joinToString(" · "), isChosen).apply {
            setOnClickListener {
                onOpen()
                finish()
            }
        }, remove, onRemove)

    private fun removable(name: PageNameView, remove: Int, onRemove: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(name, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(iconButton(this@LibraryActivity, InkR.drawable.ic_close, getString(remove)).apply {
            setOnClickListener {
                onRemove()
                rebuild()
            }
        })
    }

    private companion object {
        const val STATE_KIND = "library_kind"
    }
}
