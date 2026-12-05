package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.play.PlayerLink

/** A subfolder of the music folder, or a playlist in it. */
class FolderActivity : Activity() {
    private val folder by lazy { intent.getStringExtra(EXTRA_FOLDER) }
    private val playlist by lazy { intent.getStringExtra(EXTRA_PLAYLIST) }
    private val link = PlayerLink(this) { bar.show(it) }
    private lateinit var header: LinearLayout
    private lateinit var shelf: ShelfView
    private lateinit var bar: NowPlayingBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val empty = if (playlist != null) R.string.playlist_empty else R.string.folder_empty
        shelf = ShelfView(this, link, empty)
        bar = NowPlayingBar(this, link)
        val name = Library.nameOf(folder ?: playlist.orEmpty()).let { if (playlist != null) it.substringBeforeLast('.') else it }
        header = InkHeader.of(this, name, ::finish)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header)
            addView(shelf.view, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(bar.view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
    }

    override fun onStart() {
        super.onStart()
        link.start()
        val tree = MusicFolder(this).tree ?: return finish()
        Libraries.cached(tree)?.let { show(tree, it) }
        Libraries.refresh(tree) { library -> if (!isDestroyed) if (library == null) finish() else show(tree, library) }
    }

    override fun onStop() {
        link.stop()
        super.onStop()
    }

    private fun show(tree: DocumentTree, library: Library) {
        val content = playlist?.let { path ->
            val text = library.playlist(path)?.let { readText(tree, it.documentId) } ?: return finish()
            Shelf.playlist(this, link, tree, library, path, text)
        } ?: folder?.takeIf(library::hasFolder)?.let { Shelf.folder(this, link, tree, library, it) } ?: return finish()
        shelf.show(content, tree)
    }

    private fun readText(tree: DocumentTree, documentId: String): String? =
        runCatching { contentResolver.openInputStream(tree.documentUri(documentId))?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()

    companion object {
        private const val EXTRA_FOLDER = "folder"
        private const val EXTRA_PLAYLIST = "playlist"

        fun folderIntent(context: Context, folder: String): Intent = Intent(context, FolderActivity::class.java).putExtra(EXTRA_FOLDER, folder)

        fun playlistIntent(context: Context, playlist: String): Intent = Intent(context, FolderActivity::class.java).putExtra(EXTRA_PLAYLIST, playlist)
    }
}
