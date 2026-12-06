package io.github.andreygladkov.inkmusic.play

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.media3.common.Player
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkButtonRow
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkmusic.R
import kotlin.math.roundToInt

/**
 * The position is redrawn only every [POSITION_REFRESH_MS] and on a tap, never as a moving bar: each redraw of an
 * e-ink panel flashes and leaves traces.
 */
class PlayerActivity : Activity() {
    private val link = PlayerLink(this, ::show)
    private val handler = Handler(Looper.getMainLooper())
    private val refreshPosition = object : Runnable {
        override fun run() {
            link.player?.let(::showPosition)
            handler.postDelayed(this, POSITION_REFRESH_MS)
        }
    }
    private lateinit var title: InkTextView
    private lateinit var detail: InkTextView
    private lateinit var position: InkTextView
    private lateinit var problem: InkTextView
    private lateinit var nothing: InkTextView
    private lateinit var controls: LinearLayout
    private lateinit var toggle: InkButton
    private lateinit var shuffle: InkButton
    private lateinit var repeat: InkButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = dp(PADDING_DP)
        title = InkTextView(this).apply {
            textScale = InkStyle.TITLE_SCALE
            isBold = true
            gravity = Gravity.CENTER
            maxLines = TITLE_LINES
        }
        detail = InkTextView(this).apply { gravity = Gravity.CENTER }
        position = InkTextView(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, padding, 0, padding)
            setOnClickListener { link.player?.let(::showPosition) }
        }
        problem = InkTextView(this).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        nothing = InkTextView(this).apply {
            setText(R.string.nothing_playing)
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        toggle = control(R.drawable.ic_play, R.string.play) { link.player?.let(Queue::togglePlay) }
        shuffle = InkButton(this).apply {
            setText(R.string.shuffle)
            setOnClickListener { link.player?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
        }
        repeat = InkButton(this).apply { setOnClickListener { link.player?.let { it.repeatMode = nextRepeat(it.repeatMode) } } }
        controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            addView(InkButtonRow(this@PlayerActivity, padding, 1f).apply {
                addButton(control(R.drawable.ic_skip_previous, R.string.previous) { link.player?.seekToPrevious() })
                addButton(toggle)
                addButton(control(R.drawable.ic_skip_next, R.string.next) { link.player?.seekToNext() })
            })
            addView(InkButtonRow(this@PlayerActivity, padding, 1f).apply {
                addButton(shuffle)
                addButton(repeat)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = padding })
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@PlayerActivity, getString(R.string.now_playing), ::finish,
                InkHeader.button(this@PlayerActivity, R.drawable.ic_queue, getString(R.string.queue)) { startActivity(QueueActivity.intent(this@PlayerActivity)) }))
            addView(LinearLayout(this@PlayerActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(padding, padding, padding, padding)
                listOf(title, detail, position, problem, nothing).forEach { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(controls, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
    }

    override fun onStart() {
        super.onStart()
        link.start()
        handler.postDelayed(refreshPosition, POSITION_REFRESH_MS)
    }

    override fun onStop() {
        handler.removeCallbacks(refreshPosition)
        link.stop()
        super.onStop()
    }

    private fun show(player: Player) {
        val hasQueue = player.mediaItemCount > 0
        nothing.visibility = if (hasQueue) View.GONE else View.VISIBLE
        listOf(title, detail, position, controls).forEach { it.visibility = if (hasQueue) View.VISIBLE else View.GONE }
        if (!hasQueue) {
            problem.visibility = View.GONE
            return
        }
        val metadata = player.mediaMetadata
        title.text = Queue.title(player.currentMediaItem, metadata)
        val about = listOfNotNull(metadata.artist ?: metadata.albumArtist, metadata.albumTitle).joinToString(" · ")
        detail.text = about
        detail.visibility = if (about.isEmpty()) View.GONE else View.VISIBLE
        showPosition(player)
        problem.text = player.playerError?.let { getString(R.string.cannot_play, title.text) }
        problem.visibility = if (player.playerError != null) View.VISIBLE else View.GONE
        val isOn = Queue.isOn(player)
        toggle.icon = if (isOn) R.drawable.ic_pause else R.drawable.ic_play
        toggle.contentDescription = getString(if (isOn) R.string.pause else R.string.play)
        shuffle.isSelected = player.shuffleModeEnabled
        repeat.setText(REPEAT_LABELS.getValue(player.repeatMode))
        repeat.isSelected = player.repeatMode != Player.REPEAT_MODE_OFF
    }

    private fun showPosition(player: Player) {
        position.text = Durations.position(player.currentPosition, player.duration)
    }

    private fun control(@DrawableRes icon: Int, @StringRes description: Int, onClick: () -> Unit) = InkButton(this).apply {
        this.icon = icon
        iconSizeDp = CONTROL_ICON_DP
        contentDescription = getString(description)
        setOnClickListener { onClick() }
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val POSITION_REFRESH_MS = 15_000L
        private const val PADDING_DP = 16f
        private const val CONTROL_ICON_DP = 36f
        private const val TITLE_LINES = 4
        private val REPEAT_LABELS = mapOf(
            Player.REPEAT_MODE_OFF to R.string.repeat_off,
            Player.REPEAT_MODE_ALL to R.string.repeat_all,
            Player.REPEAT_MODE_ONE to R.string.repeat_one,
        )

        fun nextRepeat(mode: Int) = when (mode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }

        fun intent(context: Context): Intent = Intent(context, PlayerActivity::class.java)
    }
}
