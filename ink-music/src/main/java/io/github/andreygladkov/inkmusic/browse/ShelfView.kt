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

/** A folder's or an album's rows, with Play at the start of their page row. */
class ShelfView(private val activity: Activity, private val link: PlayerLink, @StringRes empty: Int) {
    private val entries = EntryList(activity, empty)
    private var queue: () -> List<MediaItem> = { emptyList() }
    private val play = iconButton(activity, R.drawable.ic_play, activity.getString(R.string.play)).apply {
        setOnClickListener { startQueue(shuffle = false) }
        visibility = View.INVISIBLE
    }
    val pages get() = entries.list
    val view: View get() = entries.view

    /** Null while there is nothing to play. */
    var shuffle: InkAction? = null
        private set

    init {
        pages.addFooterView(play, atStart = true)
    }

    fun show(shelf: Shelf, context: Shelf.Context) {
        val canPlay = shelf.tracks.isNotEmpty()
        play.visibility = if (canPlay) View.VISIBLE else View.INVISIBLE
        shuffle = if (canPlay) InkAction(R.drawable.ic_shuffle, activity.getString(R.string.shuffle)) { startQueue(shuffle = true) } else null
        queue = { Queue.items(context.tree, context.catalog, shelf.tracks) }
        entries.show(shelf.entries)
    }

    fun clear() {
        play.visibility = View.INVISIBLE
        shuffle = null
    }

    private fun startQueue(shuffle: Boolean) {
        val player = link.player ?: return
        Queue.play(activity, player, queue(), 0, shuffle)
        activity.startActivity(PlayerActivity.intent(activity))
    }
}
