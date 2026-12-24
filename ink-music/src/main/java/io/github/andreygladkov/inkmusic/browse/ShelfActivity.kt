package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.library.Catalog
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.TagIndex
import io.github.andreygladkov.inkmusic.play.PlayerLink

/** A subfolder of the music folder, a playlist in it, an artist's albums or an album's tracks. */
class ShelfActivity : Activity() {
    private val kind by lazy { intent.getStringExtra(EXTRA_KIND).orEmpty() }
    private val name by lazy { intent.getStringExtra(EXTRA_NAME).orEmpty() }
    private val link = PlayerLink(this) { bar.show(it) }
    private val onTags: () -> Unit = { if (TagIndex.music.progress == null || kind == KIND_ARTIST || kind == KIND_ALBUM) library?.let(::show) }
    private val onLibrary: (Uri, Library) -> Unit = { uri, found -> if (uri == tree?.uri && found !== library) show(found) }
    private lateinit var header: View
    private lateinit var shelf: ShelfView
    private lateinit var bar: NowPlayingBar
    private val menu by lazy { InkActionMenu(this).apply { visibility = View.INVISIBLE } }

    /** Beside the arrow and the page buttons a narrow screen has no room for both Play and Shuffle. */
    private val isNarrow get() = resources.configuration.screenWidthDp < NARROW_SCREEN_DP
    private var tree: DocumentTree? = null
    private var library: Library? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shelf = ShelfView(this, link, if (kind == KIND_PLAYLIST) R.string.playlist_empty else R.string.folder_empty)
        shelf.pages.addFooterView(InkHeader.back(this, ::finish), atStart = true)
        if (!isNarrow) shelf.pages.addFooterView(shelf.play)
        shelf.pages.addFooterView(menu)
        bar = NowPlayingBar(this, link)
        header = InkHeader.of(this, title(), null)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header)
            addView(shelf.view, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(bar.view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(shelf.pages.detachFooter(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
    }

    override fun onStart() {
        super.onStart()
        link.start()
        TagIndex.music.observe(onTags)
        Libraries.music.observe(onLibrary)
        val tree = MusicFolder(this).tree ?: return finish()
        this.tree = tree
        Libraries.music.cached(tree)?.let(::show) ?: Libraries.music.refresh(tree) { found ->
            if (!isDestroyed) if (found == null) finish() else if (found !== library) show(found)
        }
    }

    override fun onStop() {
        TagIndex.music.forget(onTags)
        Libraries.music.forget(onLibrary)
        link.stop()
        super.onStop()
    }

    /** An artist or an album not found while tags are still being read may only be not read yet. */
    private fun show(library: Library) {
        this.library = library
        val tree = tree ?: return
        val context = Shelf.Context(this, link, tree, Catalog.of(library, TagIndex.music.tags))
        val content = when (kind) {
            KIND_FOLDER -> name.takeIf(library::hasFolder)?.let { Shelf.folder(context, it) }
            KIND_PLAYLIST -> library.playlist(name)?.let { readText(tree, it.documentId) }?.let { Shelf.playlist(context, name, it) }
            KIND_ARTIST -> context.catalog.artist(name)?.let { Shelf.artist(context, it) }
            KIND_ALBUM -> context.catalog.album(name)?.let { Shelf.album(context, it) }
            else -> null
        }
        if (content == null) {
            if (TagIndex.music.isComplete || kind == KIND_FOLDER || kind == KIND_PLAYLIST) finish()
            return
        }
        InkHeader.setTitle(header, content.title)
        shelf.show(content, context)
        menu.actions = listOfNotNull(shelf.playAll.takeIf { isNarrow }, shelf.shuffle)
        menu.visibility = if (menu.actions.isEmpty()) View.INVISIBLE else View.VISIBLE
    }

    private fun title(): String = when (kind) {
        KIND_PLAYLIST -> Library.nameOf(name).substringBeforeLast('.')
        KIND_FOLDER, KIND_ARTIST -> Library.nameOf(name)
        else -> ""
    }

    private fun readText(tree: DocumentTree, documentId: String): String? =
        runCatching { contentResolver.openInputStream(tree.documentUri(documentId))?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()

    companion object {
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_NAME = "name"
        private const val KIND_FOLDER = "folder"
        private const val KIND_PLAYLIST = "playlist"
        private const val KIND_ARTIST = "artist"
        private const val KIND_ALBUM = "album"
        private const val NARROW_SCREEN_DP = 360

        fun folderIntent(context: Context, folder: String) = intent(context, KIND_FOLDER, folder)

        fun playlistIntent(context: Context, playlist: String) = intent(context, KIND_PLAYLIST, playlist)

        fun artistIntent(context: Context, artist: String) = intent(context, KIND_ARTIST, artist)

        fun albumIntent(context: Context, albumKey: String) = intent(context, KIND_ALBUM, albumKey)

        private fun intent(context: Context, kind: String, name: String): Intent =
            Intent(context, ShelfActivity::class.java).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_NAME, name)
    }
}
