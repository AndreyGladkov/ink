package io.github.andreygladkov.inkmusic.play

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import io.github.andreygladkov.ink.inkPrefs

/**
 * The sleep timer is kept in preferences, set by the player screen and carried out by [Watch] in the playback service,
 * so it fires with the screen closed. Its end is on the clock counted from boot, which a change of the time leaves
 * alone; that clock starts again at zero, so a timer from an earlier boot, told by its boot count, is off.
 */
object SleepTimer {
    sealed interface Choice {
        data object Off : Choice
        data class Minutes(val minutes: Int, val endsAtMs: Long) : Choice
        data object ChapterEnd : Choice
    }

    private val STEPS = listOf(15, 30, 45, 60)
    private const val PREF_MINUTES = "sleep_minutes"
    private const val PREF_ENDS_AT = "sleep_ends_at_ms"
    private const val PREF_CHAPTER_END = "sleep_chapter_end"
    private const val PREF_BOOT = "sleep_boot"

    fun current(context: Context): Choice {
        val prefs = context.inkPrefs()
        if (prefs.getInt(PREF_BOOT, -1) != boot(context)) return Choice.Off
        if (prefs.getBoolean(PREF_CHAPTER_END, false)) return Choice.ChapterEnd
        val endsAt = prefs.getLong(PREF_ENDS_AT, 0)
        val minutes = prefs.getInt(PREF_MINUTES, 0)
        val left = endsAt - now()
        return if (minutes > 0 && left > 0 && left <= minutes * MINUTE_MS) Choice.Minutes(minutes, endsAt) else Choice.Off
    }

    fun next(context: Context) {
        val next = when (val choice = current(context)) {
            Choice.Off -> STEPS.first()
            is Choice.Minutes -> STEPS.getOrNull(STEPS.indexOf(choice.minutes) + 1)
            Choice.ChapterEnd -> 0
        }
        context.inkPrefs().edit {
            putBoolean(PREF_CHAPTER_END, next == null)
            putInt(PREF_MINUTES, next ?: 0)
            putLong(PREF_ENDS_AT, if (next != null && next > 0) now() + next * MINUTE_MS else 0)
            putInt(PREF_BOOT, boot(context))
        }
    }

    fun minutesLeft(choice: Choice.Minutes): Int = ((choice.endsAtMs - now() + MINUTE_MS - 1) / MINUTE_MS).toInt().coerceAtLeast(1)

    fun untilMinutesLeftChange(choice: Choice.Minutes): Long = ((choice.endsAtMs - now() - 1) % MINUTE_MS + 1).coerceAtLeast(1)

    fun clear(context: Context) = context.inkPrefs().edit {
        remove(PREF_CHAPTER_END)
        remove(PREF_MINUTES)
        remove(PREF_ENDS_AT)
        remove(PREF_BOOT)
    }

    private const val MINUTE_MS = 60_000L

    private fun now() = SystemClock.elapsedRealtime()

    private fun boot(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    /** The timer is set for a book: it goes off with the book's end or when the music takes over the queue. */
    class Watch(private val context: Context, private val player: Player) {
        private val handler = Handler(Looper.getMainLooper())
        private val fire = Runnable { sleep() }
        private val onPrefs = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PREF_ENDS_AT || key == PREF_CHAPTER_END || key == null) schedule()
        }
        private val onPlayer = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val choice = current(context)
                if (choice == Choice.Off) return
                if (!Queue.isBook(player)) return clear(context)
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && choice == Choice.ChapterEnd) {
                    player.seekTo(player.currentMediaItemIndex, 0)
                    sleep()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && current(context) != Choice.Off) clear(context)
            }
        }

        fun start() {
            context.inkPrefs().registerOnSharedPreferenceChangeListener(onPrefs)
            player.addListener(onPlayer)
            schedule()
        }

        fun stop() {
            handler.removeCallbacks(fire)
            context.inkPrefs().unregisterOnSharedPreferenceChangeListener(onPrefs)
            player.removeListener(onPlayer)
        }

        private fun schedule() {
            handler.removeCallbacks(fire)
            val choice = current(context) as? Choice.Minutes ?: return
            handler.postDelayed(fire, (choice.endsAtMs - now()).coerceAtLeast(0))
        }

        private fun sleep() {
            player.pause()
            clear(context)
        }
    }
}
