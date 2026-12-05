package io.github.andreygladkov.inkmusic.play

import android.content.Context
import androidx.core.content.edit
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.inkmusic.books.Book
import io.github.andreygladkov.inkmusic.library.Catalog
import io.github.andreygladkov.inkmusic.library.Track

object Queue {
    /**
     * A controller hands items to the session without their uri, so it also travels as the request's media uri,
     * from which [PlaybackService] puts it back.
     */
    fun items(tree: DocumentTree, catalog: Catalog, tracks: List<Track>): List<MediaItem> = items(tree, catalog, tracks, null)

    fun chapters(tree: DocumentTree, catalog: Catalog, book: Book): List<MediaItem> = items(tree, catalog, book.chapters, book)

    private fun items(tree: DocumentTree, catalog: Catalog, tracks: List<Track>, book: Book?): List<MediaItem> = tracks.map { track ->
        val uri = tree.documentUri(track.documentId)
        val tags = catalog.tags(track)
        MediaItem.Builder()
            .setMediaId(book?.let { Book.chapterId(it.path, track.path) } ?: track.path)
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setDisplayTitle(catalog.title(track))
                    .setTitle(tags?.title)
                    .setArtist(tags?.artist)
                    .setAlbumArtist(tags?.albumArtist)
                    .setAlbumTitle(book?.title ?: tags?.album)
                    .setMediaType(if (book != null) MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER else MediaMetadata.MEDIA_TYPE_MUSIC)
                    .setArtworkUri(catalog.library.cover(track.folder)?.let(tree::documentUri))
                    .build(),
            )
            .build()
    }

    /** With [shuffle] the queue starts at the first item of the player's new shuffle order. */
    fun play(context: Context, player: Player, items: List<MediaItem>, index: Int, shuffle: Boolean? = null) {
        if (items.isEmpty()) return
        if (isBook(player)) restoreMusicModes(context, player)
        shuffle?.let { player.shuffleModeEnabled = it }
        if (shuffle == true) player.setMediaItems(items, true) else player.setMediaItems(items, index, C.TIME_UNSET)
        player.prepare()
        player.play()
    }

    /** A book plays in order and stops at its end; the music's shuffle and repeat come back with the music. */
    fun playBook(context: Context, player: Player, chapters: List<MediaItem>, index: Int, positionMs: Long) {
        if (chapters.isEmpty()) return
        if (!isBook(player)) keepMusicModes(context, player)
        player.shuffleModeEnabled = false
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.setMediaItems(chapters, index.coerceIn(chapters.indices), positionMs)
        player.prepare()
        player.play()
    }

    fun isBook(player: Player) = Book.bookOf(player.currentMediaItem?.mediaId) != null

    private fun keepMusicModes(context: Context, player: Player) = context.inkPrefs().edit {
        putBoolean(PREF_MUSIC_SHUFFLE, player.shuffleModeEnabled)
        putInt(PREF_MUSIC_REPEAT, player.repeatMode)
    }

    private fun restoreMusicModes(context: Context, player: Player) {
        val prefs = context.inkPrefs()
        player.shuffleModeEnabled = prefs.getBoolean(PREF_MUSIC_SHUFFLE, false)
        player.repeatMode = prefs.getInt(PREF_MUSIC_REPEAT, Player.REPEAT_MODE_OFF)
    }

    /** A player left idle by a restored queue or an error, or one at the end, needs preparing or rewinding first; a finished book starts over. */
    fun togglePlay(player: Player) {
        if (isOn(player)) return player.pause()
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (player.playbackState == Player.STATE_ENDED) {
            if (isBook(player)) player.seekTo(0, 0) else player.seekToDefaultPosition(player.currentMediaItemIndex)
        }
        player.play()
    }

    /** Playing, or about to once it has buffered: the moment to offer a pause. */
    fun isOn(player: Player) = player.playWhenReady && player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED

    /** An item restored without a name, such as one saved by an older version, falls back to its file's name. */
    fun title(item: MediaItem?, metadata: MediaMetadata?): String =
        (metadata?.title ?: item?.mediaMetadata?.title ?: item?.mediaMetadata?.displayTitle)?.toString()?.takeIf { it.isNotBlank() }
            ?: item?.mediaId?.substringAfterLast('/')?.substringBeforeLast('.').orEmpty()

    private const val PREF_MUSIC_SHUFFLE = "music_shuffle"
    private const val PREF_MUSIC_REPEAT = "music_repeat"

    /** The queue in the order it plays, shuffled or not. */
    fun inPlayOrder(player: Player): List<Int> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val shuffle = player.shuffleModeEnabled
        return generateSequence(timeline.getFirstWindowIndex(shuffle)) { index ->
            timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle).takeIf { it != C.INDEX_UNSET }
        }.toList()
    }
}
