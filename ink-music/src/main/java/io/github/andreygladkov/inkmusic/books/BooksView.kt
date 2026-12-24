package io.github.andreygladkov.inkmusic.books

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.media3.common.Player
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.twoLines
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.browse.EntryList
import io.github.andreygladkov.inkmusic.library.Catalog
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.TagIndex
import io.github.andreygladkov.inkmusic.library.Tags
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import io.github.andreygladkov.inkmusic.play.PlayerLink
import io.github.andreygladkov.inkmusic.play.Queue
import io.github.andreygladkov.inkmusic.settings.FolderPicker
import kotlin.math.roundToInt

/** The books of the books folder and how far each has been listened to; a list redrawn only once its tags are read. */
class BooksView(private val activity: Activity, private val link: PlayerLink, private val onLoaded: () -> Unit = {}) {
    private val places = BookPlaces(activity)
    private val list = EntryList(activity, R.string.no_books)
    val pages get() = list.list
    private val onTags: () -> Unit = { if (TagIndex.books.progress == null) shown?.let { (tree, library) -> show(tree, library) } }
    private var shown: Pair<DocumentTree, Library>? = null
    private val padding = (PADDING_DP * activity.resources.displayMetrics.density).roundToInt()
    private val messageText = InkTextView(activity).apply { gravity = Gravity.CENTER }
    private val choose = InkButton(activity).apply {
        setText(R.string.choose_folder)
        setOnClickListener { if (!FolderPicker.open(activity, MusicFolder.Kind.BOOKS)) messageText.setText(R.string.no_picker) }
    }
    private val message = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(padding, padding, padding, padding)
        addView(messageText)
        addView(choose, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = padding })
        visibility = View.GONE
    }

    val view: View = FrameLayout(activity).apply {
        addView(list.view)
        addView(message, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
    }

    fun start() {
        TagIndex.books.observe(onTags)
        refresh()
    }

    fun stop() = TagIndex.books.forget(onTags)

    fun reindex() {
        val tree = folder().tree ?: return
        Libraries.books.reindex(tree) { found -> onFound(tree, found) }
    }

    fun refresh() {
        val tree = folder().tree ?: return showMessage(R.string.books_needed, canChoose = true)
        val cached = Libraries.books.cached(tree)
        if (cached != null) show(tree, cached) else showMessage(R.string.reading_books, canChoose = false)
        Libraries.books.refresh(tree) { found ->
            onFound(tree, found)
            Libraries.books.checkForChanges(tree, onLoaded)
        }
    }

    private fun onFound(tree: DocumentTree, found: Library?) {
        if (activity.isDestroyed) return
        onLoaded()
        if (folder().tree?.uri != tree.uri) return
        when {
            found == null -> showMessage(R.string.books_unavailable, canChoose = true)
            found !== shown?.second -> show(tree, found)
        }
    }

    private fun show(tree: DocumentTree, library: Library) {
        shown = tree to library
        message.visibility = View.GONE
        list.view.visibility = View.VISIBLE
        val tags = TagIndex.books.tags
        val catalog = Catalog.of(library, tags)
        list.show(Book.all(library).map { book -> EntryList.Entry(book.path, twoLines(book.title, about(book, tags))) { open(tree, catalog, book) } })
    }

    private fun about(book: Book, tags: Map<String, Tags>): String {
        val author = book.chapters.firstNotNullOfOrNull { tags[it.path]?.let { found -> found.artist ?: found.albumArtist } }
        val status = when (val status = places.status(book, tags)) {
            BookPlaces.Status.New -> activity.getString(R.string.book_new)
            BookPlaces.Status.Finished -> activity.getString(R.string.book_finished)
            is BookPlaces.Status.Listening -> {
                val chapter = activity.getString(R.string.book_chapter, status.chapter, status.chapters).takeIf { status.chapters > 1 || status.percent == null }
                listOfNotNull(chapter, status.percent?.let { activity.getString(R.string.book_percent, it) }).joinToString(" · ")
            }
        }
        return listOfNotNull(author, status).joinToString(" · ")
    }

    private fun open(tree: DocumentTree, catalog: Catalog, book: Book) {
        val player = link.player ?: return
        val isPlaying = Book.bookOf(player.currentMediaItem?.mediaId) == book.path
        if (isPlaying && player.playbackState != Player.STATE_ENDED) {
            if (!Queue.isOn(player)) Queue.togglePlay(player)
        } else {
            val resume = places.of(book.path)?.takeUnless { it.isFinished }
            val index = resume?.let { book.chapters.indexOfFirst { chapter -> chapter.path == it.chapter } }?.takeIf { it >= 0 }
            Queue.playBook(activity, player, Queue.chapters(tree, catalog, book), index ?: 0, if (index != null) resume.positionMs else 0)
        }
        activity.startActivity(PlayerActivity.intent(activity))
    }

    private fun showMessage(@StringRes text: Int, canChoose: Boolean) {
        shown = null
        messageText.setText(text)
        choose.visibility = if (canChoose) View.VISIBLE else View.GONE
        message.visibility = View.VISIBLE
        list.view.visibility = View.INVISIBLE
    }

    private fun folder() = MusicFolder(activity, MusicFolder.Kind.BOOKS)

    private companion object {
        const val PADDING_DP = 16f
    }
}
