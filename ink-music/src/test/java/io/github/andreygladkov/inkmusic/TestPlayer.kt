package io.github.andreygladkov.inkmusic

import android.os.Looper
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.andreygladkov.inkmusic.play.PlayerConnection

/** A player that only keeps the state the screens ask for, handed to them in place of the service's controller. */
class TestPlayer : SimpleBasePlayer(Looper.getMainLooper()) {
    var items: List<MediaItem> = emptyList()
        private set
    var index = 0
        private set
    var positionMs = 0L
    var durationMs = 200_000L
    var playing = false
        private set
    var prepared = false
        private set
    var shuffle = false
        private set
    var repeat = Player.REPEAT_MODE_OFF
        private set
    var error: PlaybackException? = null
    val tags = mutableMapOf<Int, MediaMetadata>()
    private var generation = 0

    fun load(vararg titles: String, at: Int = 0, artist: String? = null, artwork: String? = null) {
        items = titles.mapIndexed { i, title ->
            MediaItem.Builder().setMediaId("$i/$title.mp3").setUri("content://test/$i")
                .setMediaMetadata(MediaMetadata.Builder().setDisplayTitle(title).setArtist(artist).setArtworkUri(artwork?.toUri()).build()).build()
        }
        index = at
        prepared = true
        generation++
        invalidateState()
    }

    fun update() = invalidateState()

    override fun getState(): State = State.Builder()
        .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
        .setPlaylist(items.mapIndexed { i, item ->
            MediaItemData.Builder("$generation:$i").setMediaItem(item).setDurationUs(durationMs * 1000).apply { tags[i]?.let(::setMediaMetadata) }.build()
        })
        .setCurrentMediaItemIndex(index)
        .setContentPositionMs { positionMs }
        .setPlayWhenReady(playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        .setPlaybackState(if (items.isEmpty() || !prepared || error != null) Player.STATE_IDLE else Player.STATE_READY)
        .setShuffleModeEnabled(shuffle)
        .setRepeatMode(repeat)
        .setPlayerError(error)
        .build()

    override fun handleSetMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long): ListenableFuture<*> {
        items = mediaItems
        index = if (startIndex == C.INDEX_UNSET) 0 else startIndex
        positionMs = if (startPositionMs == C.TIME_UNSET) 0 else startPositionMs
        prepared = false
        generation++
        return Futures.immediateVoidFuture()
    }

    override fun handlePrepare(): ListenableFuture<*> {
        prepared = true
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        playing = playWhenReady
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        if (mediaItemIndex != C.INDEX_UNSET) index = mediaItemIndex
        this.positionMs = if (positionMs == C.TIME_UNSET) 0 else positionMs
        return Futures.immediateVoidFuture()
    }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
        shuffle = shuffleModeEnabled
        return Futures.immediateVoidFuture()
    }

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
        repeat = repeatMode
        return Futures.immediateVoidFuture()
    }

    companion object {
        private val serviceConnect = PlayerConnection.connect
        private val stayConnected: () -> Unit = {}

        /** Every screen started from now on gets [player] at once, until [disconnect]. */
        fun connect(player: TestPlayer) {
            PlayerConnection.connect = { _, onReady ->
                onReady(player)
                stayConnected
            }
        }

        fun disconnect() {
            PlayerConnection.connect = serviceConnect
        }
    }
}
