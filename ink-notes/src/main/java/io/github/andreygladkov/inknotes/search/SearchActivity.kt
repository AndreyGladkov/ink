package io.github.andreygladkov.inknotes.search

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.twoLines
import io.github.andreygladkov.inknotes.R
import io.github.andreygladkov.inknotes.browse.EntryList
import io.github.andreygladkov.inknotes.index.Match
import io.github.andreygladkov.inknotes.index.NoteIndex
import io.github.andreygladkov.inknotes.index.NoteSearch
import io.github.andreygladkov.inknotes.note.NoteActivity
import io.github.andreygladkov.inknotes.vault.Listing
import io.github.andreygladkov.inknotes.vault.Listings
import io.github.andreygladkov.inknotes.vault.Vault
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class SearchActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var field: InkEditText
    private lateinit var results: EntryList
    private lateinit var indexing: InkTextView
    private var listing: Listing? = null
    private var asked = 0
    private val update = Runnable { showResults() }
    private val onIndexChanged: () -> Unit = {
        showIndexing()
        main.removeCallbacks(update)
        main.postDelayed(update, TYPING_PAUSE_MS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        field = InkEditText(this).apply {
            isBordered = true
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            contentDescription = getString(R.string.search)
            setText(intent.getStringExtra(EXTRA_QUERY).orEmpty())
            setSelection(text.length)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    main.removeCallbacks(update)
                    main.postDelayed(update, TYPING_PAUSE_MS)
                }
            })
        }
        results = EntryList(this, R.string.search_nothing)
        results.list.addFooterView(InkHeader.back(this, ::finish), atStart = true)
        val pageRow = checkNotNull(results.list.detachFooter())
        indexing = InkTextView(this).apply {
            textScale = InkStyle.SECONDARY_SCALE
            setPadding(dp(PADDING_DP), dp(GAP_DP), dp(PADDING_DP), dp(GAP_DP))
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@SearchActivity, FrameLayout(this@SearchActivity).apply {
                setPadding(0, 0, dp(PADDING_DP), 0)
                addView(field)
            }, null))
            addView(indexing)
            addView(results.view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(pageRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }, underKeyboard = pageRow)
        if (field.text.isEmpty()) field.requestFocus()
        NoteIndex.observe(onIndexChanged)
        showIndexing()
        load()
    }

    override fun onDestroy() {
        super.onDestroy()
        NoteIndex.forget(onIndexChanged)
        main.removeCallbacks(update)
    }

    private fun load() {
        val tree = Vault(this).tree ?: return finish()
        Listings.cached(tree)?.let {
            listing = it
            showResults()
        }
        Listings.refresh(tree) { found ->
            if (isDestroyed || found == null) return@refresh
            listing = found
            showResults()
        }
    }

    private fun showIndexing() {
        val progress = NoteIndex.progress
        indexing.text = progress?.let { getString(R.string.reading_vault_progress, it.done, it.total) }.orEmpty()
        indexing.visibility = if (progress == null) View.GONE else View.VISIBLE
    }

    private fun showResults() {
        val listing = listing ?: return
        val query = field.text.toString()
        val facts = NoteIndex.notes
        val ask = ++asked
        searcher.execute {
            val found = NoteSearch.find(query, listing.notes, facts)
            main.post { if (!isDestroyed && ask == asked) show(found, query) }
        }
    }

    private fun show(found: List<Match>, query: String) {
        results.show(found.map { match ->
            val detail = listOf(match.note.folder, match.snippet).filter { it.isNotEmpty() }.joinToString(" · ")
            EntryList.Entry("note:${match.note.path}", if (detail.isEmpty()) match.note.name else twoLines(match.note.name, detail)) {
                startActivity(NoteActivity.intent(this, match.note))
            }
        }, showsEmpty = query.isNotBlank())
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        /** Results wait for a pause in typing, since every redraw costs the e-ink panel a refresh. */
        private const val TYPING_PAUSE_MS = 400L
        private const val PADDING_DP = 16f
        private const val GAP_DP = 8f
        private const val EXTRA_QUERY = "query"
        private val searcher = Executors.newSingleThreadExecutor()

        fun intent(context: Context, query: String = ""): Intent = Intent(context, SearchActivity::class.java).putExtra(EXTRA_QUERY, query)
    }
}
