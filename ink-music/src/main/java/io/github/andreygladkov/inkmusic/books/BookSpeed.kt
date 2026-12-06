package io.github.andreygladkov.inkmusic.books

import androidx.media3.common.Player

/**
 * Each book plays at the speed it was left at, and music at normal speed. The service sets it as the queue changes:
 * a screen setting it beside a new queue could have it land first, and save the book being left at the new speed.
 */
class BookSpeed(private val places: BookPlaces) {
    private var book: String? = null
    private var isFollowing = false

    fun follow(player: Player) {
        val current = Book.bookOf(player.currentMediaItem?.mediaId)
        if (isFollowing && current == book) return
        isFollowing = true
        book = current
        val speed = current?.let(places::of)?.speed ?: 1f
        if (player.playbackParameters.speed != speed) player.setPlaybackSpeed(speed)
    }
}
