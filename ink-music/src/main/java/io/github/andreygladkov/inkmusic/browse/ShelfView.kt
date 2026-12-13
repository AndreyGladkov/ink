package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.view.View
import androidx.annotation.StringRes
import androidx.media3.common.MediaItem
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import io.github.andreygladkov.inkmusic.play.PlayerLink
import io.github.andreygladkov.inkmusic.play.Queue

class ShelfView(private val activity: Activity, private val link: PlayerLink, @StringRes empty: Int, actionsInHeader: Boolean = false) {
    private val entries = EntryList(activity, empty)
    private var queue: () -> List<MediaItem> = { emptyList() }
    private val actions: List<View> = if (actionsInHeader) {
        listOf(
            InkHeader.button(activity, R.drawable.ic_shuffle, activity.getString(R.string.shuffle)) { startQueue(shuffle = true) },
            InkHeader.button(activity, R.drawable.ic_play, activity.getString(R.string.play)) { startQueue(shuffle = false) },
        )
    } else {
        emptyList()
    }
    val headerActions: List<View> = actions

    val view: View = entries.view

    fun show(shelf: Shelf, context: Shelf.Context) {
        actions.forEach { it.visibility = if (shelf.tracks.isEmpty()) View.GONE else View.VISIBLE }
        queue = { Queue.items(context.tree, context.catalog, shelf.tracks) }
        entries.show(shelf.entries)
    }

    private fun startQueue(shuffle: Boolean) {
        val player = link.player ?: return
        Queue.play(activity, player, queue(), 0, shuffle)
        activity.startActivity(PlayerActivity.intent(activity))
    }
}
