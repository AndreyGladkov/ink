package io.github.andreygladkov.inkmusic.play

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.inkmusic.library.Catalog
import io.github.andreygladkov.inkmusic.library.Track

object Queue {
    /**
     * A controller hands items to the session without their uri, so it also travels as the request's media uri,
     * from which [PlaybackService] puts it back.
     */
    fun items(tree: DocumentTree, catalog: Catalog, tracks: List<Track>): List<MediaItem> = tracks.map { track ->
        val uri = tree.documentUri(track.documentId)
        val tags = catalog.tags(track)
        MediaItem.Builder()
            .setMediaId(track.path)
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setDisplayTitle(catalog.title(track))
                    .setTitle(tags?.title)
                    .setArtist(tags?.artist)
                    .setAlbumArtist(tags?.albumArtist)
                    .setAlbumTitle(tags?.album)
                    .setArtworkUri(catalog.library.cover(track.folder)?.let(tree::documentUri))
                    .build(),
            )
            .build()
    }

    /** With [shuffle] the queue starts at the first item of the player's new shuffle order. */
    fun play(player: Player, items: List<MediaItem>, index: Int, shuffle: Boolean? = null) {
        if (items.isEmpty()) return
        shuffle?.let { player.shuffleModeEnabled = it }
        if (shuffle == true) player.setMediaItems(items, true) else player.setMediaItems(items, index, C.TIME_UNSET)
        player.prepare()
        player.play()
    }

    /** A player left idle by a restored queue or an error, or one at the end, needs preparing or rewinding first. */
    fun togglePlay(player: Player) {
        if (isOn(player)) return player.pause()
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition(player.currentMediaItemIndex)
        player.play()
    }

    /** Playing, or about to once it has buffered: the moment to offer a pause. */
    fun isOn(player: Player) = player.playWhenReady && player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED

    /** An item restored without a name, such as one saved by an older version, falls back to its file's name. */
    fun title(item: MediaItem?, metadata: MediaMetadata?): String =
        (metadata?.title ?: item?.mediaMetadata?.title ?: item?.mediaMetadata?.displayTitle)?.toString()?.takeIf { it.isNotBlank() }
            ?: item?.mediaId?.substringAfterLast('/')?.substringBeforeLast('.').orEmpty()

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
