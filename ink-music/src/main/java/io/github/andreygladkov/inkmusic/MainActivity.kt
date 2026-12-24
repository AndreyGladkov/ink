package io.github.andreygladkov.inkmusic

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.core.content.edit
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.shared.SharedSettings
import io.github.andreygladkov.ink.ui.BackToStart
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTabRow
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkmusic.books.BooksView
import io.github.andreygladkov.inkmusic.browse.NowPlayingBar
import io.github.andreygladkov.inkmusic.browse.Shelf
import io.github.andreygladkov.inkmusic.browse.ShelfView
import io.github.andreygladkov.inkmusic.browse.TaggedList
import io.github.andreygladkov.inkmusic.library.Catalog
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.TagIndex
import io.github.andreygladkov.inkmusic.play.PlayerLink
import io.github.andreygladkov.inkmusic.search.SearchActivity
import io.github.andreygladkov.inkmusic.settings.FolderPicker
import io.github.andreygladkov.inkmusic.settings.SettingsActivity
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class MainActivity : Activity() {
    private val link = PlayerLink(this) { bar.show(it) }
    private val onTags: () -> Unit = { shown?.let { (tree, library) -> show(tree, library) } }
    private lateinit var pageRows: Map<Tab, View>
    private val menus by lazy { Tab.entries.associateWith { InkActionMenu(this) } }
    private lateinit var tabBar: InkTabBar<Tab>
    private lateinit var lists: FrameLayout
    private lateinit var shelf: ShelfView
    private lateinit var artists: TaggedList
    private lateinit var albums: TaggedList
    private lateinit var books: BooksView
    private lateinit var bar: NowPlayingBar
    private lateinit var outdated: View
    private lateinit var message: LinearLayout
    private lateinit var messageText: InkTextView
    private lateinit var chooseFolder: InkButton
    private var appearance: List<Any>? = null
    private var shown: Pair<DocumentTree, Library>? = null
    private var startTab = Tab.FOLDERS
    private val backToStart = BackToStart(this) { tabBar.select(startTab) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shelf = ShelfView(this, link, R.string.folder_empty).apply { pages.addFooterView(play, atStart = true) }
        artists = TaggedList(this, R.string.no_artists)
        albums = TaggedList(this, R.string.folder_empty)
        books = BooksView(this, link, ::showLibraryState)
        bar = NowPlayingBar(this, link)
        outdated = outdated()
        tabBar = InkTabBar(this, Tab.entries, inkPrefs().getBoolean(InkTabBar.PREF_LABELS, InkTabBar.LABELS_BY_DEFAULT), ::selectTab, floating = true)
        pageRows = mapOf(
            Tab.FOLDERS to pageRow(shelf.pages, Tab.FOLDERS),
            Tab.ARTISTS to pageRow(artists.pages, Tab.ARTISTS),
            Tab.ALBUMS to pageRow(albums.pages, Tab.ALBUMS),
            Tab.BOOKS to pageRow(books.pages, Tab.BOOKS),
        )
        lists = FrameLayout(this).apply {
            addView(shelf.view)
            addView(artists.view)
            addView(albums.view)
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(FrameLayout(this@MainActivity).apply {
                addView(lists)
                addView(message(), FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
                addView(books.view)
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(outdated, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(bar.view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(InkTabRow(this@MainActivity, tabBar), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(FrameLayout(this@MainActivity).apply {
                pageRows.values.forEach { addView(it, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        appearance = currentAppearance()
        startTab = inkPrefs().getString(PREF_LAST_TAB, null)?.let { name -> Tab.entries.find { it.name == name } } ?: Tab.FOLDERS
        tabBar.select(startTab)
    }

    override fun onStart() {
        super.onStart()
        link.start()
        TagIndex.music.observe(onTags)
        refresh()
        books.start()
        showLibraryState()
    }

    override fun onResume() {
        super.onResume()
        if (currentAppearance() != appearance) recreate()
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!backToStart.onBackPressed()) @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onStop() {
        TagIndex.music.forget(onTags)
        books.stop()
        link.stop()
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (FolderPicker.choseFolder(this, requestCode, resultCode, data)) {
            refresh()
            books.refresh()
        }
    }

    private fun refresh() {
        val tree = MusicFolder(this).tree ?: return showMessage(R.string.folder_needed, canChoose = true)
        val cached = Libraries.music.cached(tree)
        if (cached != null) show(tree, cached) else showMessage(R.string.reading_library, canChoose = false)
        Libraries.music.refresh(tree) { found ->
            if (isDestroyed || MusicFolder(this).tree?.uri != tree.uri) return@refresh
            when {
                found == null -> showMessage(R.string.folder_unavailable, canChoose = true)
                found !== shown?.second -> show(tree, found)
            }
            Libraries.music.checkForChanges(tree, ::showLibraryState)
        }
    }

    /** The button of the actions stays inverted while the folders are walked, which can take minutes for a large library. */
    private fun reindex() {
        if (Libraries.music.isReindexing || Libraries.books.isReindexing) return
        MusicFolder(this).tree?.let(::reindexMusic)
        books.reindex()
        showLibraryState()
    }

    private fun reindexMusic(tree: DocumentTree) {
        Libraries.music.reindex(tree) { found ->
            if (isDestroyed) return@reindex
            showLibraryState()
            if (MusicFolder(this).tree?.uri != tree.uri) return@reindex
            when {
                found == null -> showMessage(R.string.folder_unavailable, canChoose = true)
                found !== shown?.second -> show(tree, found)
            }
        }
    }

    private fun showLibraryState() {
        val isReindexing = Libraries.music.isReindexing || Libraries.books.isReindexing
        val isOutdated = Libraries.music.isOutdated || Libraries.books.isOutdated
        menus.values.forEach { it.isBusy = isReindexing }
        outdated.visibility = if (isOutdated && !isReindexing) View.VISIBLE else View.GONE
    }

    private fun show(tree: DocumentTree, library: Library) {
        val isNew = shown?.second !== library
        shown = tree to library
        val context = Shelf.Context(this, link, tree, Catalog.of(library, TagIndex.music.tags))
        if (isNew || TagIndex.music.progress == null) showFolders(context)
        artists.show { Shelf.artists(context).entries }
        albums.show { Shelf.albums(context).entries }
        tabBar.selected?.let(::showTab)
    }

    private fun showFolders(context: Shelf.Context) {
        shelf.show(Shelf.folder(context, ""), context)
        menus.getValue(Tab.FOLDERS).actions = actionsOf(Tab.FOLDERS)
    }

    private fun showMessage(@StringRes text: Int, canChoose: Boolean) {
        shown = null
        shelf.clear()
        menus.getValue(Tab.FOLDERS).actions = actionsOf(Tab.FOLDERS)
        messageText.setText(text)
        chooseFolder.visibility = if (canChoose) View.VISIBLE else View.GONE
        tabBar.selected?.let(::showTab)
    }

    private fun selectTab(tab: Tab) {
        inkPrefs().edit { putString(PREF_LAST_TAB, tab.name) }
        showTab(tab)
    }

    private fun showTab(tab: Tab) {
        backToStart.isAway = tab != startTab
        val isMusic = tab != Tab.BOOKS
        val folder = MusicFolder(this, if (isMusic) MusicFolder.Kind.MUSIC else MusicFolder.Kind.BOOKS)
        menus.getValue(tab).visibility = if (folder.tree != null) View.VISIBLE else View.INVISIBLE
        books.view.visibility = if (isMusic) View.INVISIBLE else View.VISIBLE
        message.visibility = if (isMusic && shown == null) View.VISIBLE else View.GONE
        lists.visibility = if (isMusic && shown != null) View.VISIBLE else View.INVISIBLE
        shelf.view.visibility = if (tab == Tab.FOLDERS) View.VISIBLE else View.INVISIBLE
        artists.view.visibility = if (tab == Tab.ARTISTS) View.VISIBLE else View.INVISIBLE
        albums.view.visibility = if (tab == Tab.ALBUMS) View.VISIBLE else View.INVISIBLE
        pageRows.forEach { (t, row) -> row.visibility = if (t == tab) View.VISIBLE else View.INVISIBLE }
    }

    /** What a tab's list can do besides its main action at the row's end, and settings on its page number. */
    private fun pageRow(pages: InkPagedList, tab: Tab): View = pages.run {
        addFooterView(menus.getValue(tab).apply { actions = actionsOf(tab) })
        setPageNumberAction(InkR.drawable.ic_settings, getString(InkR.string.settings)) { startActivity(SettingsActivity.intent(this@MainActivity)) }
        detachFooter()
    }

    private fun actionsOf(tab: Tab): List<InkAction> {
        val reindex = InkAction(R.drawable.ic_refresh, getString(R.string.reindex), onClick = ::reindex)
        if (tab == Tab.BOOKS) return listOf(reindex)
        val search = InkAction(R.drawable.ic_search, getString(R.string.search)) { if (shown != null) startActivity(SearchActivity.intent(this)) }
        return listOfNotNull(shelf.shuffle.takeIf { tab == Tab.FOLDERS }, search, reindex)
    }

    private fun outdated() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(InkHeader.line(this@MainActivity))
        addView(InkButton(this@MainActivity).apply {
            setText(R.string.folder_changed)
            icon = R.drawable.ic_refresh
            iconPosition = InkButton.IconPosition.START
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            isBordered = false
            setOnClickListener { reindex() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        visibility = View.GONE
    }

    private fun message() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = (PADDING_DP * resources.displayMetrics.density).roundToInt()
        setPadding(padding, padding, padding, padding)
        messageText = InkTextView(this@MainActivity).apply { gravity = Gravity.CENTER }
        addView(messageText)
        chooseFolder = InkButton(this@MainActivity).apply {
            setText(R.string.choose_folder)
            setOnClickListener { if (!FolderPicker.open(this@MainActivity)) messageText.setText(R.string.no_picker) }
        }
        addView(chooseFolder, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = padding })
        visibility = View.GONE
        message = this
    }

    private fun currentAppearance(): List<Any> = SharedSettings.look(this)

    private companion object {
        const val PREF_LAST_TAB = "last_tab"
        const val PADDING_DP = 16f
    }
}
