package io.github.andreygladkov.inknotes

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
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.ui.BackToStart
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTabRow
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inknotes.browse.Entries
import io.github.andreygladkov.inknotes.browse.EntryList
import io.github.andreygladkov.inknotes.note.NoteActivity
import io.github.andreygladkov.inknotes.note.ReadingMemory
import io.github.andreygladkov.inknotes.search.SearchActivity
import io.github.andreygladkov.inknotes.settings.SettingsActivity
import io.github.andreygladkov.inknotes.settings.VaultPicker
import io.github.andreygladkov.inknotes.vault.Listing
import io.github.andreygladkov.inknotes.vault.Listings
import io.github.andreygladkov.inknotes.vault.Vault
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class MainActivity : Activity() {
    private lateinit var pageRows: Map<EntryList, View>
    private lateinit var tabBar: InkTabBar<Tab>
    private lateinit var folders: EntryList
    private lateinit var recent: EntryList
    private lateinit var lists: FrameLayout
    private lateinit var message: LinearLayout
    private lateinit var messageText: InkTextView
    private lateinit var chooseVault: InkButton
    private var listing: Listing? = null
    private var appearance: List<Any>? = null
    private var startTab = Tab.FOLDERS
    private val backToStart = BackToStart(this) { tabBar.select(startTab) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        folders = EntryList(this, R.string.folder_empty)
        recent = EntryList(this, R.string.no_notes)
        tabBar = InkTabBar(this, Tab.entries, inkPrefs().getBoolean(InkTabBar.PREF_LABELS, InkTabBar.LABELS_BY_DEFAULT), ::showTab, floating = true)
        lists = FrameLayout(this).apply {
            addView(folders.view)
            addView(recent.view)
        }
        pageRows = listOf(folders, recent).associateWith(::pageRow)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(FrameLayout(this@MainActivity).apply {
                addView(lists)
                addView(message(), FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(InkTabRow(this@MainActivity, tabBar), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(FrameLayout(this@MainActivity).apply {
                pageRows.values.forEach { addView(it, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        appearance = currentAppearance()
        startTab = inkPrefs().getString(PREF_LAST_TAB, null)?.let { name -> Tab.entries.find { it.name == name } } ?: Tab.FOLDERS
        tabBar.select(startTab)
        if (savedInstanceState == null) ReadingMemory.lastNote(this)?.let { startActivity(NoteActivity.intent(this, it.path, it.documentId)) }
    }

    override fun onStart() {
        super.onStart()
        refresh()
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

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (VaultPicker.choseVault(this, requestCode, resultCode, data)) refresh()
    }

    private fun refresh() {
        val tree = Vault(this).tree ?: return showMessage(R.string.vault_needed, canChoose = true)
        val cached = Listings.cached(tree)
        if (cached != null) show(cached) else showMessage(R.string.reading_vault, canChoose = false)
        Listings.refresh(tree) { found ->
            if (isDestroyed || Vault(this).tree?.uri != tree.uri) return@refresh
            if (found == null) showMessage(R.string.vault_unavailable, canChoose = true) else show(found)
        }
    }

    private fun show(listing: Listing) {
        this.listing = listing
        message.visibility = View.GONE
        lists.visibility = View.VISIBLE
        tabBar.visibility = View.VISIBLE
        backToStart.isAway = tabBar.selected != startTab
        folders.show(Entries.folder(this, listing, ""))
        recent.show(Entries.recent(this, listing))
    }

    private fun showMessage(@StringRes text: Int, canChoose: Boolean) {
        listing = null
        messageText.setText(text)
        chooseVault.visibility = if (canChoose) View.VISIBLE else View.GONE
        message.visibility = View.VISIBLE
        lists.visibility = View.INVISIBLE
        tabBar.visibility = View.GONE
        backToStart.isAway = false
    }

    private fun showTab(tab: Tab) {
        inkPrefs().edit { putString(PREF_LAST_TAB, tab.name) }
        backToStart.isAway = tab != startTab
        folders.view.visibility = if (tab == Tab.FOLDERS) View.VISIBLE else View.INVISIBLE
        recent.view.visibility = if (tab == Tab.RECENT) View.VISIBLE else View.INVISIBLE
        pageRows.forEach { (entries, row) -> row.visibility = if (entries.view.visibility == View.VISIBLE) View.VISIBLE else View.INVISIBLE }
    }

    /** Search at the row's end and settings on its page number, for each tab's list. */
    private fun pageRow(entries: EntryList): View = entries.list.run {
        addFooterView(iconButton(this@MainActivity, R.drawable.ic_search, getString(R.string.search)).apply {
            setOnClickListener { if (listing != null) startActivity(SearchActivity.intent(this@MainActivity)) }
        })
        setPageNumberAction(InkR.drawable.ic_settings, getString(InkR.string.settings)) { startActivity(SettingsActivity.intent(this@MainActivity)) }
        checkNotNull(detachFooter())
    }

    private fun message() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = (PADDING_DP * resources.displayMetrics.density).roundToInt()
        setPadding(padding, padding, padding, padding)
        messageText = InkTextView(this@MainActivity).apply { gravity = Gravity.CENTER }
        addView(messageText)
        chooseVault = InkButton(this@MainActivity).apply {
            setText(R.string.choose_vault)
            setOnClickListener { if (!VaultPicker.open(this@MainActivity)) messageText.setText(R.string.no_picker) }
        }
        addView(chooseVault, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = padding })
        visibility = View.GONE
        message = this
    }

    private fun currentAppearance(): List<Any> = listOf(
        InkStyle.of(this),
        inkPrefs().getBoolean(InkTabBar.PREF_LABELS, InkTabBar.LABELS_BY_DEFAULT),
        inkPrefs().getBoolean(InkPagedList.PREF_SCROLL, false),
    )

    private companion object {
        const val PREF_LAST_TAB = "last_tab"
        const val PADDING_DP = 16f
    }
}
