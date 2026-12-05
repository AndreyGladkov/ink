package io.github.andreygladkov.inkmusic.play

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import androidx.media3.common.Player
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkmusic.R

/** The queue in the order it plays; the playing track is filled, and a tap plays another. */
class QueueActivity : Activity() {
    private val link = PlayerLink(this, ::show)
    private lateinit var list: InkPagedList
    private var order: List<Int> = emptyList()
    private var current = -1
    private var shown: List<Any>? = null
    private val rows = object : InkPagedList.Adapter {
        override val count: Int get() = order.size
        override fun itemId(position: Int) = position.toLong()
        override fun createView(position: Int) = row(order[position])
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = InkPagedList(this)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@QueueActivity, getString(R.string.queue), ::finish))
            addView(list, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        })
    }

    override fun onStart() {
        super.onStart()
        link.start()
    }

    override fun onStop() {
        link.stop()
        super.onStop()
    }

    private fun show(player: Player) {
        val order = Queue.inPlayOrder(player)
        val current = player.currentMediaItemIndex
        val key = listOf(order, current, player.mediaItemCount)
        if (key == shown) return
        val isFirst = shown == null
        shown = key
        this.order = order
        this.current = current
        list.replaceAdapter(rows, if (isFirst) order.indexOf(current).coerceAtLeast(0) else list.firstPosition)
    }

    private fun row(index: Int) = InkButton(this).apply {
        val player = link.player
        text = player?.let { Queue.title(it.getMediaItemAt(index), null) }.orEmpty()
        isBordered = false
        isSelected = index == current
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setOnClickListener {
            val playing = link.player ?: return@setOnClickListener
            playing.seekTo(index, 0)
            if (!Queue.isOn(playing)) Queue.togglePlay(playing)
            finish()
        }
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, QueueActivity::class.java)
    }
}
