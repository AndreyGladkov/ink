package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.media3.common.Player
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import io.github.andreygladkov.inkmusic.play.PlayerLink
import io.github.andreygladkov.inkmusic.play.Queue

class NowPlayingBar(private val activity: Activity, private val link: PlayerLink) {
    private val title = InkButton(activity).apply {
        isBordered = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setOnClickListener { activity.startActivity(PlayerActivity.intent(activity)) }
    }
    private val shuffle = iconButton(activity, R.drawable.ic_shuffle, activity.getString(R.string.shuffle)).apply {
        setOnClickListener { link.player?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    }
    private val toggle = iconButton(activity, R.drawable.ic_play, activity.getString(R.string.play)).apply {
        setOnClickListener { link.player?.let(Queue::togglePlay) }
    }

    val view: View = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        addView(InkHeader.line(activity))
        addView(LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(title, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(shuffle, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(toggle, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        visibility = View.GONE
    }

    fun show(player: Player?) {
        val hasQueue = player != null && player.mediaItemCount > 0
        view.visibility = if (hasQueue) View.VISIBLE else View.GONE
        if (player == null || !hasQueue) return
        title.text = Queue.title(player.currentMediaItem, player.mediaMetadata)
        shuffle.isSelected = player.shuffleModeEnabled
        shuffle.visibility = if (Queue.isBook(player)) View.GONE else View.VISIBLE
        val isOn = Queue.isOn(player)
        toggle.icon = if (isOn) R.drawable.ic_pause else R.drawable.ic_play
        toggle.contentDescription = activity.getString(if (isOn) R.string.pause else R.string.play)
    }
}
