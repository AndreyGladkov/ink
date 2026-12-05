package io.github.andreygladkov.inkmusic.play

import android.content.ComponentName
import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

/** Screens talk to the player of [PlaybackService] through a controller; tests hand them a player of their own. */
object PlayerConnection {
    @VisibleForTesting
    var connect: (Context, (Player) -> Unit) -> (() -> Unit) = ::connectToService

    private fun connectToService(context: Context, onReady: (Player) -> Unit): () -> Unit {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            if (!future.isCancelled) runCatching { future.get() }.getOrNull()?.let(onReady)
        }, ContextCompat.getMainExecutor(context))
        return { MediaController.releaseFuture(future) }
    }
}

/** A screen's hold on the player while it is started, redrawn on every change the player reports. */
class PlayerLink(private val context: Context, private val onChange: (Player) -> Unit) : Player.Listener {
    var player: Player? = null
        private set
    private var release: (() -> Unit)? = null
    private var connection = 0

    /** A connection a stop has given up on can still report in, and a test's connects at once, so each start counts its own. */
    fun start() {
        if (release != null) return
        val current = ++connection
        release = PlayerConnection.connect(context) { connected ->
            if (current != connection) return@connect
            player = connected
            connected.addListener(this)
            onChange(connected)
        }
    }

    fun stop() {
        connection++
        player?.removeListener(this)
        player = null
        release?.invoke()
        release = null
    }

    override fun onEvents(player: Player, events: Player.Events) = onChange(player)
}
