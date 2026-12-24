package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.view.View
import androidx.annotation.StringRes
import androidx.media3.common.MediaItem
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import io.github.andreygladkov.inkmusic.play.PlayerLink
import io.github.andreygladkov.inkmusic.play.Queue

/** A folder's or an album's rows, with [play] or [playAll] and [shuffle] for the screen to put into their page row. */
class ShelfView(private val activity: Activity, private val link: PlayerLink, @StringRes empty: Int) {
    private val entries = EntryList(activity, empty)
    private var queue: () -> List<MediaItem> = { emptyList() }
    val play: View = iconButton(activity, R.drawable.ic_play, activity.getString(R.string.play)).apply {
        setOnClickListener { startQueue(shuffle = false) }
        visibility = View.INVISIBLE
    }
    val pages get() = entries.list
    val view: View get() = entries.view

    /** What [play] does, for a menu; like [shuffle], null while there is nothing to play. */
    var playAll: InkAction? = null
        private set
    var shuffle: InkAction? = null
        private set

    fun show(shelf: Shelf, context: Shelf.Context) {
        val canPlay = shelf.tracks.isNotEmpty()
        play.visibility = if (canPlay) View.VISIBLE else View.INVISIBLE
        playAll = if (canPlay) InkAction(R.drawable.ic_play, activity.getString(R.string.play)) { startQueue(shuffle = false) } else null
        shuffle = if (canPlay) InkAction(R.drawable.ic_shuffle, activity.getString(R.string.shuffle)) { startQueue(shuffle = true) } else null
        queue = { Queue.items(context.tree, context.catalog, shelf.tracks) }
        entries.show(shelf.entries)
    }

    fun clear() {
        play.visibility = View.INVISIBLE
        playAll = null
        shuffle = null
    }

    private fun startQueue(shuffle: Boolean) {
        val player = link.player ?: return
        Queue.play(activity, player, queue(), 0, shuffle)
        activity.startActivity(PlayerActivity.intent(activity))
    }
}
