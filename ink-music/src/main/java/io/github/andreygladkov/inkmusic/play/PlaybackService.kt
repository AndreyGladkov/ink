package io.github.andreygladkov.inkmusic.play

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.andreygladkov.inkmusic.books.Book
import io.github.andreygladkov.inkmusic.books.BookPlaces
import io.github.andreygladkov.inkmusic.books.BookSpeed
import io.github.andreygladkov.inkmusic.sound.AudioFxOutput
import io.github.andreygladkov.inkmusic.sound.SoundWatch

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val memory by lazy { PlaybackMemory(this) }
    private val places by lazy { BookPlaces(this) }
    private val speed by lazy { BookSpeed(places) }
    private var sleep: SleepTimer.Watch? = null
    private var sound: SoundWatch? = null
    private val handler = Handler(Looper.getMainLooper())
    private val saveWhilePlaying = object : Runnable {
        override fun run() {
            session?.player?.let(::save)
            handler.postDelayed(this, SAVE_INTERVAL_MS)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        memory.restore()?.applyTo(player)
        speed.follow(player)
        player.addListener(listener)
        sleep = SleepTimer.Watch(this, player).also { it.start() }
        sound = SoundWatch(this, player, AudioFxOutput()).also { it.start(player.audioSessionId) }
        val playerScreen = PendingIntent.getActivity(this, 0, Intent(this, PlayerActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, QueueNamesPlayer(player)).setSessionActivity(playerScreen).setCallback(callback).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        handler.removeCallbacks(saveWhilePlaying)
        sleep?.stop()
        sleep = null
        sound?.stop()
        sound = null
        session?.run {
            save(player)
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED)) speed.follow(player)
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_PLAYBACK_PARAMETERS_CHANGED, Player.EVENT_POSITION_DISCONTINUITY)) save(player)
            if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
                handler.removeCallbacks(saveWhilePlaying)
                if (player.isPlaying) handler.postDelayed(saveWhilePlaying, SAVE_INTERVAL_MS)
            }
        }

        @OptIn(UnstableApi::class)
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            val player = session?.player ?: return
            if (Book.bookOf(oldPosition.mediaItem?.mediaId) != Book.bookOf(newPosition.mediaItem?.mediaId)) places.saveLeft(oldPosition, player.playbackParameters.speed)
        }

        /** A file that cannot be decoded, or was deleted by a sync, is skipped rather than stopping the queue. */
        override fun onPlayerError(error: PlaybackException) {
            val player = session?.player ?: return
            if (!player.hasNextMediaItem()) return
            player.seekToNextMediaItem()
            player.prepare()
        }
    }

    private fun save(player: Player) {
        memory.save(player)
        places.save(player)
    }

    private val callback = object : MediaSession.Callback {
        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>): ListenableFuture<List<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { item ->
                val uri = item.requestMetadata.mediaUri
                if (item.localConfiguration != null || uri == null) item else item.buildUpon().setUri(uri).build()
            })

        @OptIn(UnstableApi::class)
        override fun onPlaybackResumption(mediaSession: MediaSession, controller: MediaSession.ControllerInfo): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val saved = memory.restore() ?: return Futures.immediateFailedFuture(UnsupportedOperationException())
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(saved.items, saved.index, saved.positionMs))
        }
    }

    private companion object {
        const val SAVE_INTERVAL_MS = 30_000L
    }
}
