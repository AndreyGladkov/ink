package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.text.SpannableStringBuilder
import android.text.Spanned
import androidx.annotation.DrawableRes
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.ui.IconSpan
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.Playlists
import io.github.andreygladkov.inkmusic.library.Track
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import io.github.andreygladkov.inkmusic.play.PlayerLink
import io.github.andreygladkov.inkmusic.play.Queue
import io.github.andreygladkov.ink.R as InkR

/** What a folder or a playlist screen lists, and what its Play and Shuffle buttons queue. */
class Shelf(val title: String, val entries: List<EntryList.Entry>, val tracks: List<Track>) {
    companion object {
        fun folder(activity: Activity, link: PlayerLink, tree: DocumentTree, library: Library, folder: String): Shelf {
            val own = library.tracksIn(folder)
            val entries = library.subfolders(folder).map { path ->
                EntryList.Entry("folder:$path", label(activity, Library.nameOf(path), InkR.drawable.ic_chevron_right, after = true)) {
                    activity.startActivity(FolderActivity.folderIntent(activity, path))
                }
            } + library.playlistsIn(folder).map { playlist ->
                EntryList.Entry("playlist:${playlist.path}", label(activity, playlist.name, R.drawable.ic_playlist, after = false)) {
                    activity.startActivity(FolderActivity.playlistIntent(activity, playlist.path))
                }
            } + trackEntries(activity, link, tree, own)
            val title = if (folder.isEmpty()) library.name else Library.nameOf(folder)
            return Shelf(title, entries, library.tracksUnder(folder))
        }

        fun playlist(activity: Activity, link: PlayerLink, tree: DocumentTree, library: Library, path: String, text: String): Shelf? {
            val playlist = library.playlist(path) ?: return null
            val tracks = Playlists.tracks(library, playlist, text)
            return Shelf(playlist.name, trackEntries(activity, link, tree, tracks), tracks)
        }

        private fun trackEntries(activity: Activity, link: PlayerLink, tree: DocumentTree, tracks: List<Track>): List<EntryList.Entry> {
            val items by lazy { Queue.items(tree, tracks) }
            return tracks.mapIndexed { index, track ->
                EntryList.Entry("track:$index:${track.path}", track.name) {
                    val player = link.player ?: return@Entry
                    Queue.play(player, items, index)
                    activity.startActivity(PlayerActivity.intent(activity))
                }
            }
        }

        private fun label(activity: Activity, name: String, @DrawableRes icon: Int, after: Boolean): CharSequence {
            val label = SpannableStringBuilder()
            if (!after) label.append(ICON).append(' ')
            label.append(name)
            if (after) label.append(' ').append(ICON)
            val at = if (after) label.length - 1 else 0
            label.setSpan(IconSpan(activity, icon), at, at + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return label
        }

        private const val ICON = '›'
    }
}
