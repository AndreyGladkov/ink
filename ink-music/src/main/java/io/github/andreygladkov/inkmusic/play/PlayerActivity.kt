package io.github.andreygladkov.inkmusic.play

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkButtonRow
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkmusic.MainActivity
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.sound.EqualizerActivity
import io.github.andreygladkov.inkmusic.sound.Sound
import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * The position ticks each second only while this screen shows and the music plays: every tick costs the e-ink panel
 * a partial redraw and wakes the phone.
 */
class PlayerActivity : Activity() {
    private val link = PlayerLink(this, ::show)
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { link.player?.let(::showPosition) }
    private val sleepTick = Runnable { showSleep() }
    private lateinit var coverLoader: CoverLoader
    private lateinit var cover: ImageView
    private lateinit var progress: ProgressLine
    private lateinit var title: InkTextView
    private lateinit var detail: InkTextView
    private lateinit var position: InkTextView
    private lateinit var problem: InkTextView
    private lateinit var nothing: InkTextView
    private lateinit var chapter: InkTextView
    private lateinit var controls: LinearLayout
    private lateinit var musicControls: View
    private lateinit var bookControls: View
    private lateinit var toggles: List<InkButton>
    private val sound by lazy { InkActionMenu(this) }
    private lateinit var speed: InkButton
    private lateinit var sleep: InkButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = dp(PADDING_DP)
        val isShort = resources.configuration.screenHeightDp < SHORT_SCREEN_DP
        cover = CoverView(this, dp(MIN_COVER_DP), dp(COVER_DP)) { sizePx -> coverLoader.fit(sizePx) }.apply { visibility = View.GONE }
        coverLoader = CoverLoader(this, dp(COVER_DP)) { bitmap ->
            cover.setImageBitmap(bitmap)
            cover.visibility = if (bitmap == null) View.GONE else View.VISIBLE
        }
        val touchPadding = dp((InkButton.MIN_HEIGHT_DP - ProgressLine.BAR_DP) / 2)
        progress = ProgressLine(this).apply {
            setPadding(padding, touchPadding, padding, touchPadding)
            onSeek = { fraction -> link.player?.let { seek(it, fraction) } }
        }
        title = InkTextView(this).apply {
            textScale = InkStyle.TITLE_SCALE
            isBold = true
            gravity = Gravity.CENTER
            maxLines = if (isShort) SHORT_TITLE_LINES else TITLE_LINES
            ellipsize = TextUtils.TruncateAt.END
        }
        detail = InkTextView(this).apply {
            gravity = Gravity.CENTER
            maxLines = if (isShort) SHORT_DETAIL_LINES else DETAIL_LINES
            ellipsize = TextUtils.TruncateAt.END
        }
        chapter = InkTextView(this).apply {
            textScale = InkStyle.SECONDARY_SCALE
            gravity = Gravity.CENTER
        }
        position = InkTextView(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, padding)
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
        toggles = List(2) { control(R.drawable.ic_play, R.string.play) { link.player?.let(Queue::togglePlay) } }
        speed = InkButton(this).apply { setOnClickListener { link.player?.let { it.setPlaybackSpeed(nextSpeed(it.playbackParameters.speed)) } } }
        sleep = InkButton(this).apply {
            setOnClickListener {
                SleepTimer.next(this@PlayerActivity)
                showSleep()
            }
        }
        musicControls = joinedRow(listOf(
            control(R.drawable.ic_skip_previous, R.string.previous) { link.player?.seekToPrevious() },
            toggles[0],
            control(R.drawable.ic_skip_next, R.string.next) { link.player?.seekToNext() },
        ))
        bookControls = controlRows(padding,
            listOf(
                control(R.drawable.ic_skip_previous, R.string.chapter_previous) { link.player?.seekToPrevious() },
                jump(R.string.back_30, R.string.back_30_description, -JUMP_MS),
                toggles[1],
                jump(R.string.forward_30, R.string.forward_30_description, JUMP_MS),
                control(R.drawable.ic_skip_next, R.string.chapter_next) { link.player?.seekToNext() },
            ),
            listOf(speed, sleep))
        controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            addView(musicControls)
            addView(bookControls)
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@PlayerActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(padding, padding, padding, padding)
                addView(cover, LinearLayout.LayoutParams(MATCH_PARENT, dp(COVER_DP), 1f).apply { bottomMargin = padding })
                listOf(title, detail, chapter).forEach { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
                addView(progress, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                listOf(position, problem, nothing).forEach { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(controls, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(pageRow(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        chapter.visibility = View.GONE
        showPlayback(false)
    }

    private fun showPlayback(isShown: Boolean) =
        listOf(title, detail, progress, position, controls, sound).forEach { it.visibility = if (isShown) View.VISIBLE else View.GONE }

    private fun pageRow() = LinearLayout(this).apply {
        addView(InkHeader.back(context, ::leave))
        addView(Space(context), LinearLayout.LayoutParams(0, 0, 1f))
        addView(iconButton(context, R.drawable.ic_queue, getString(R.string.queue)).apply {
            setOnClickListener { startActivity(QueueActivity.intent(this@PlayerActivity)) }
        })
        addView(sound)
    }

    /** Opened from the notification, the player may have no screen under it to go back to. */
    private fun leave() {
        if (isTaskRoot) startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onStart() {
        super.onStart()
        link.start()
    }

    override fun onStop() {
        handler.removeCallbacks(tick)
        handler.removeCallbacks(sleepTick)
        link.stop()
        super.onStop()
    }

    private fun show(player: Player) {
        val hasQueue = player.mediaItemCount > 0
        nothing.visibility = if (hasQueue) View.GONE else View.VISIBLE
        showPlayback(hasQueue)
        if (!hasQueue) {
            problem.visibility = View.GONE
            chapter.visibility = View.GONE
            handler.removeCallbacks(tick)
            coverLoader.load(MediaMetadata.EMPTY)
            return
        }
        prepareRestoredQueue(player)
        val metadata = player.mediaMetadata
        coverLoader.load(metadata)
        title.text = Queue.title(player.currentMediaItem, metadata)
        val about = listOfNotNull(metadata.artist ?: metadata.albumArtist, metadata.albumTitle).joinToString(" · ")
        detail.text = about
        detail.visibility = if (about.isEmpty()) View.GONE else View.VISIBLE
        problem.text = player.playerError?.let { getString(R.string.cannot_play, title.text) }
        problem.visibility = if (player.playerError != null) View.VISIBLE else View.GONE
        val isOn = Queue.isOn(player)
        toggles.forEach { toggle ->
            toggle.icon = if (isOn) R.drawable.ic_pause else R.drawable.ic_play
            toggle.contentDescription = getString(if (isOn) R.string.pause else R.string.play)
        }
        val isBook = Queue.isBook(player)
        listOf(musicControls, sound).forEach { it.visibility = if (isBook) View.GONE else View.VISIBLE }
        bookControls.visibility = if (isBook) View.VISIBLE else View.GONE
        chapter.visibility = if (isBook && player.mediaItemCount > 1) View.VISIBLE else View.GONE
        if (isBook) showBook(player) else showMusic(player)
        showPosition(player)
    }

    /**
     * A queue brought back after a restart knows neither its cover nor its length until it is prepared. The service
     * leaves that to this screen, since a prepared player posts its notification even while paused.
     */
    private fun prepareRestoredQueue(player: Player) {
        if (player.playbackState == Player.STATE_IDLE && player.playerError == null) player.prepare()
    }

    private fun showMusic(player: Player) {
        val repeatIcon = if (player.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat
        sound.actions = listOf(
            InkAction(R.drawable.ic_shuffle, getString(R.string.shuffle)) { link.player?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
                .apply { isOn = player.shuffleModeEnabled },
            InkAction(repeatIcon, getString(REPEAT_LABELS.getValue(player.repeatMode))) { link.player?.let { it.repeatMode = nextRepeat(it.repeatMode) } }
                .apply { isOn = player.repeatMode != Player.REPEAT_MODE_OFF },
            InkAction(R.drawable.ic_equalizer, getString(R.string.equalizer)) { startActivity(EqualizerActivity.intent(this)) }
                .apply { isOn = Sound.of(this@PlayerActivity).isOn },
        )
    }

    private fun showBook(player: Player) {
        chapter.text = getString(R.string.chapter_of, player.currentMediaItemIndex + 1, player.mediaItemCount)
        val rate = player.playbackParameters.speed
        val label = getString(R.string.speed, NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }.format(rate))
        if (speed.text.toString() != label) speed.text = label
        speed.isSelected = rate != 1f
        showSleep()
    }

    /**
     * Set only when it changes: the minutes left are checked on every tick, and a new label costs a redraw. The timer
     * runs in the service while the book is paused too, so the minutes are counted down without the position ticking.
     */
    private fun showSleep() {
        val choice = SleepTimer.current(this)
        val label = when (choice) {
            SleepTimer.Choice.Off -> getString(R.string.sleep_off)
            is SleepTimer.Choice.Minutes -> getString(R.string.sleep_minutes, SleepTimer.minutesLeft(choice))
            SleepTimer.Choice.ChapterEnd -> getString(R.string.sleep_chapter_end)
        }
        if (sleep.text.toString() != label) sleep.text = label
        sleep.isSelected = choice != SleepTimer.Choice.Off
        handler.removeCallbacks(sleepTick)
        if (choice is SleepTimer.Choice.Minutes && bookControls.isVisible) handler.postDelayed(sleepTick, SleepTimer.untilMinutesLeftChange(choice))
    }

    /** The next tick comes when the shown second changes, so the time never stands still for nearly two seconds. */
    private fun showPosition(player: Player) {
        val at = player.currentPosition
        val duration = player.duration
        position.text = Durations.position(at, duration)
        progress.fraction = if (duration > 0) at.toFloat() / duration else 0f
        if (bookControls.isVisible) showSleep()
        handler.removeCallbacks(tick)
        if (Queue.isOn(player) && player.playbackState == Player.STATE_READY) handler.postDelayed(tick, SECOND_MS - at % SECOND_MS)
    }

    private fun seek(player: Player, fraction: Float) {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        player.seekTo((duration * fraction).toLong())
        showPosition(player)
    }

    private fun jump(@StringRes label: Int, @StringRes description: Int, byMs: Long) = InkButton(this).apply {
        setText(label)
        contentDescription = getString(description)
        setOnClickListener {
            val player = link.player ?: return@setOnClickListener
            val end = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
            player.seekTo((player.currentPosition + byMs).coerceIn(0, end))
        }
    }

    private fun controlRows(padding: Int, top: List<InkButton>, bottom: List<InkButton>) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(joinedRow(top))
        addView(joinedRow(bottom), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = padding })
    }

    private fun joinedRow(buttons: List<InkButton>) = InkButtonRow(this, -dp(InkStyle.LINE_DP).coerceAtLeast(1), 1f).apply {
        buttons.forEachIndexed { index, button ->
            button.isJoinedStart = index > 0
            button.isJoinedEnd = index < buttons.lastIndex
            addButton(button)
            if (button.icon == 0) button.layoutParams.height = MATCH_PARENT
        }
    }

    private fun control(@DrawableRes icon: Int, @StringRes description: Int, onClick: () -> Unit) = InkButton(this).apply {
        this.icon = icon
        iconSizeDp = CONTROL_ICON_DP
        contentDescription = getString(description)
        setOnClickListener { onClick() }
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val SECOND_MS = 1000L
        private const val JUMP_MS = 30_000L
        private val SPEEDS = listOf(1f, 1.25f, 1.5f, 1.75f, 2f)
        private const val COVER_DP = 160f
        private const val MIN_COVER_DP = 40f
        private const val PADDING_DP = 16f
        private const val CONTROL_ICON_DP = 36f
        private const val TITLE_LINES = 4
        private const val DETAIL_LINES = 4
        private const val SHORT_SCREEN_DP = 600
        private const val SHORT_TITLE_LINES = 2
        private const val SHORT_DETAIL_LINES = 2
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

        fun nextSpeed(speed: Float) = SPEEDS.firstOrNull { it > speed + 0.01f } ?: SPEEDS.first()

        fun intent(context: Context): Intent = Intent(context, PlayerActivity::class.java)
    }
}
