package io.github.andreygladkov.inkmusic.play

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import io.github.andreygladkov.inkmusic.library.Tags

/**
 * ExoPlayer lays the tags it reads from the playing file over the names the queue gave the item, which were cleaned
 * of things like a download site's name. This shows the queue's names, and the file's, cleaned the same way, only
 * where the queue has none, as for a queue made before the tags were read.
 */
@OptIn(UnstableApi::class)
class QueueNamesPlayer(player: Player) : ForwardingSimpleBasePlayer(player) {
    private val window = Timeline.Window()

    override fun getState(): State {
        val state = super.getState()
        val timeline = state.timeline
        if (timeline.isEmpty) return state
        val index = state.currentMediaItemIndex.takeIf { it in 0 until timeline.windowCount } ?: 0
        val own = timeline.getWindow(index, window).mediaItem.mediaMetadata
        val file = state.currentMetadata
        val shown = file.buildUpon()
            .setTitle(own.title ?: clean(file.title))
            .setDisplayTitle(own.displayTitle)
            .setArtist(own.artist ?: clean(file.artist))
            .setAlbumArtist(own.albumArtist ?: clean(file.albumArtist))
            .setAlbumTitle(own.albumTitle ?: clean(file.albumTitle))
            .build()
        return state.buildUpon().setPlaylist(timeline, state.currentTracks, shown).build()
    }

    private fun clean(text: CharSequence?): String? = text?.toString()?.let(Tags::clean)
}
