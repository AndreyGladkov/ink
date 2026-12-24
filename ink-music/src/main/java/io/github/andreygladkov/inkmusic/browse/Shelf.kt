package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.text.SpannableStringBuilder
import android.text.Spanned
import androidx.annotation.DrawableRes
import androidx.media3.common.MediaItem
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.ui.IconSpan
import io.github.andreygladkov.ink.ui.twoLines
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.library.Album
import io.github.andreygladkov.inkmusic.library.Artist
import io.github.andreygladkov.inkmusic.library.Catalog
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.Playlists
import io.github.andreygladkov.inkmusic.library.Track
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import io.github.andreygladkov.inkmusic.play.PlayerLink
import io.github.andreygladkov.inkmusic.play.Queue
import io.github.andreygladkov.ink.R as InkR

/** What a list of music shows, and what its Play and Shuffle buttons queue. */
class Shelf(val title: String, val entries: List<EntryList.Entry>, val tracks: List<Track>) {
    class Context(val activity: Activity, val link: PlayerLink, val tree: DocumentTree, val catalog: Catalog) {
        val library: Library get() = catalog.library
    }

    companion object {
        fun folder(context: Context, folder: String): Shelf {
            val library = context.library
            val entries = library.subfolders(folder).map { path ->
                EntryList.Entry("folder:$path", opening(context.activity, Library.nameOf(path))) {
                    context.activity.startActivity(ShelfActivity.folderIntent(context.activity, path))
                }
            } + library.playlistsIn(folder).map { playlist ->
                EntryList.Entry("playlist:${playlist.path}", withIcon(context.activity, playlist.name, R.drawable.ic_playlist)) {
                    context.activity.startActivity(ShelfActivity.playlistIntent(context.activity, playlist.path))
                }
            } + trackEntries(context, library.tracksIn(folder)) { it.name }
            val title = if (folder.isEmpty()) library.name else Library.nameOf(folder)
            return Shelf(title, entries, library.tracksUnder(folder))
        }

        fun playlist(context: Context, path: String, text: String): Shelf? {
            val playlist = context.library.playlist(path) ?: return null
            val tracks = Playlists.tracks(context.library, playlist, text)
            return Shelf(playlist.name, trackEntries(context, tracks) { it.name }, tracks)
        }

        fun artists(context: Context): Shelf =
            Shelf("", context.catalog.artists.map { artistEntry(context, it) }, emptyList())

        fun albums(context: Context): Shelf =
            Shelf("", context.catalog.albums.map { albumEntry(context, it, withArtist = true) }, emptyList())

        fun artist(context: Context, artist: Artist): Shelf =
            Shelf(artist.name, artist.albums.map { albumEntry(context, it, withArtist = false) }, artist.tracks)

        fun album(context: Context, album: Album): Shelf =
            Shelf(album.title, trackEntries(context, album.tracks) { track -> trackLabel(context, track, withArtist = album.artist == null) }, album.tracks)

        fun artistEntry(context: Context, artist: Artist) = EntryList.Entry("artist:${artist.name}", opening(context.activity, artist.name)) {
            context.activity.startActivity(ShelfActivity.artistIntent(context.activity, artist.name))
        }

        fun albumEntry(context: Context, album: Album, withArtist: Boolean): EntryList.Entry {
            val by = artistLabel(context.activity, album).takeIf { withArtist }
            return EntryList.Entry("album:${album.key}", if (by == null) album.title else twoLines(album.title, by)) {
                context.activity.startActivity(ShelfActivity.albumIntent(context.activity, album.key))
            }
        }

        fun artistLabel(activity: Activity, album: Album): String? = album.artist ?: activity.getString(R.string.various_artists).takeIf { album.isVarious }

        fun trackLabel(context: Context, track: Track, withArtist: Boolean): CharSequence {
            val title = context.catalog.title(track)
            val artist = context.catalog.artistOf(track)?.takeIf { withArtist } ?: return title
            return twoLines(title, artist)
        }

        /** A tap plays [tracks] from the one tapped. */
        fun trackEntries(context: Context, tracks: List<Track>, label: (Track) -> CharSequence): List<EntryList.Entry> {
            val items = lazy { Queue.items(context.tree, context.catalog, tracks) }
            return tracks.mapIndexed { index, track -> EntryList.Entry("track:$index:${track.path}", label(track)) { playItems(context, items.value, index) } }
        }

        fun play(context: Context, tracks: List<Track>, index: Int) = playItems(context, Queue.items(context.tree, context.catalog, tracks), index)

        private fun playItems(context: Context, items: List<MediaItem>, index: Int) {
            val player = context.link.player ?: return
            Queue.play(context.activity, player, items, index)
            context.activity.startActivity(PlayerActivity.intent(context.activity))
        }

        private fun opening(activity: Activity, name: String) = iconLabel(activity, name, InkR.drawable.ic_chevron_right, after = true)

        private fun withIcon(activity: Activity, name: String, @DrawableRes icon: Int) = iconLabel(activity, name, icon, after = false)

        private fun iconLabel(activity: Activity, name: String, @DrawableRes icon: Int, after: Boolean): CharSequence {
            val label = SpannableStringBuilder()
            if (!after) label.append(ICON).append(' ')
            label.append(name)
            if (after) label.append(NO_BREAK_SPACE).append(ICON)
            val at = if (after) label.length - 1 else 0
            label.setSpan(IconSpan(activity, icon), at, at + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return label
        }

        private const val ICON = '›'
        private const val NO_BREAK_SPACE = '\u00A0'
    }
}
