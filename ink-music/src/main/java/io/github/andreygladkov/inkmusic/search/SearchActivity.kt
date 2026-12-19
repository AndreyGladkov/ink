package io.github.andreygladkov.inkmusic.search

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.twoLines
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.browse.EntryList
import io.github.andreygladkov.inkmusic.browse.Shelf
import io.github.andreygladkov.inkmusic.library.Catalog
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.MusicSearch
import io.github.andreygladkov.inkmusic.library.TagIndex
import io.github.andreygladkov.inkmusic.play.PlayerLink
import kotlin.math.roundToInt

/** A found track plays its album from that track. */
class SearchActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val link = PlayerLink(this) {}
    private lateinit var field: InkEditText
    private lateinit var results: EntryList
    private lateinit var reading: InkTextView
    private var tree: DocumentTree? = null
    private var library: Library? = null
    private val update = Runnable { showResults() }
    private val onLibrary: (Uri, Library) -> Unit = { uri, found -> if (uri == tree?.uri && found !== library) load(found) }
    private val onTags: () -> Unit = {
        showReading()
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
        reading = InkTextView(this).apply {
            textScale = InkStyle.SECONDARY_SCALE
            setPadding(dp(PADDING_DP), dp(GAP_DP), dp(PADDING_DP), dp(GAP_DP))
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@SearchActivity, FrameLayout(this@SearchActivity).apply {
                setPadding(0, 0, dp(PADDING_DP), 0)
                addView(field)
            }, null))
            addView(reading)
            addView(results.view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(pageRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }, underKeyboard = pageRow)
        field.requestFocus()
    }

    override fun onStart() {
        super.onStart()
        link.start()
        TagIndex.music.observe(onTags)
        Libraries.music.observe(onLibrary)
        showReading()
        val tree = MusicFolder(this).tree ?: return finish()
        this.tree = tree
        Libraries.music.cached(tree)?.let(::load) ?: Libraries.music.refresh(tree) { found -> if (!isDestroyed && found != null) load(found) }
    }

    override fun onStop() {
        TagIndex.music.forget(onTags)
        Libraries.music.forget(onLibrary)
        link.stop()
        main.removeCallbacks(update)
        super.onStop()
    }

    private fun load(library: Library) {
        this.library = library
        showResults()
    }

    private fun showReading() {
        val progress = TagIndex.music.progress
        reading.text = progress?.let { getString(R.string.reading_tags, it.done, it.total) }.orEmpty()
        reading.visibility = if (progress == null) View.GONE else View.VISIBLE
    }

    private fun showResults() {
        val tree = tree ?: return
        val library = library ?: return
        val query = field.text.toString()
        val context = Shelf.Context(this, link, tree, Catalog.of(library, TagIndex.music.tags))
        val found = MusicSearch.find(query, context.catalog)
        val tracks = found.tracks.map { track ->
            val title = context.catalog.title(track)
            val album = context.catalog.albumOf(track)
            val detail = listOfNotNull(context.catalog.artistOf(track), album?.title).joinToString(" · ")
            EntryList.Entry("track:${track.path}", if (detail.isEmpty()) title else twoLines(title, detail)) {
                val queue = album?.tracks ?: listOf(track)
                Shelf.play(context, queue, queue.indexOf(track))
            }
        }
        results.show(
            found.artists.map { Shelf.artistEntry(context, it) } + found.albums.map { Shelf.albumEntry(context, it, withArtist = true) } + tracks,
            showsEmpty = query.isNotBlank(),
        )
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        /** Results wait for a pause in typing, since every redraw costs the e-ink panel a refresh. */
        private const val TYPING_PAUSE_MS = 400L
        private const val PADDING_DP = 16f
        private const val GAP_DP = 8f

        fun intent(context: Context): Intent = Intent(context, SearchActivity::class.java)
    }
}
