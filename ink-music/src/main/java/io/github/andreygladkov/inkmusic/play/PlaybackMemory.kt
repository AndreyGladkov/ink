package io.github.andreygladkov.inkmusic.play

import android.content.Context
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import io.github.andreygladkov.ink.inkPrefs
import org.json.JSONArray
import org.json.JSONObject

/** The queue, where it stood and how it plays, kept so that it comes back after the app or the phone restarts. */
class PlaybackMemory(private val context: Context) {
    class Saved(val items: List<MediaItem>, val index: Int, val positionMs: Long, val shuffle: Boolean, val repeatMode: Int) {
        fun applyTo(player: Player) {
            player.shuffleModeEnabled = shuffle
            player.repeatMode = repeatMode
            player.setMediaItems(items, index, positionMs)
        }
    }

    fun save(player: Player) {
        val queue = JSONArray()
        for (index in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(index)
            val uri = item.localConfiguration?.uri ?: item.requestMetadata.mediaUri ?: continue
            queue.put(JSONObject().put(KEY_ID, item.mediaId).put(KEY_URI, uri.toString()).put(KEY_TITLE, item.mediaMetadata.displayTitle?.toString().orEmpty()))
        }
        context.inkPrefs().edit {
            putString(PREF_QUEUE, queue.toString())
            putInt(PREF_INDEX, player.currentMediaItemIndex)
            putLong(PREF_POSITION, player.currentPosition)
            putBoolean(PREF_SHUFFLE, player.shuffleModeEnabled)
            putInt(PREF_REPEAT, player.repeatMode)
        }
    }

    fun restore(): Saved? {
        val prefs = context.inkPrefs()
        val queue = runCatching { JSONArray(prefs.getString(PREF_QUEUE, null) ?: return null) }.getOrNull() ?: return null
        val items = (0 until queue.length()).map { index ->
            val saved = queue.getJSONObject(index)
            val uri = saved.getString(KEY_URI).toUri()
            MediaItem.Builder()
                .setMediaId(saved.getString(KEY_ID))
                .setUri(uri)
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
                .setMediaMetadata(MediaMetadata.Builder().setDisplayTitle(saved.optString(KEY_TITLE)).build())
                .build()
        }
        if (items.isEmpty()) return null
        val index = prefs.getInt(PREF_INDEX, 0).coerceIn(items.indices)
        return Saved(items, index, prefs.getLong(PREF_POSITION, 0).coerceAtLeast(0), prefs.getBoolean(PREF_SHUFFLE, false), prefs.getInt(PREF_REPEAT, Player.REPEAT_MODE_OFF))
    }

    private companion object {
        const val PREF_QUEUE = "playback_queue"
        const val PREF_INDEX = "playback_index"
        const val PREF_POSITION = "playback_position_ms"
        const val PREF_SHUFFLE = "playback_shuffle"
        const val PREF_REPEAT = "playback_repeat"
        const val KEY_ID = "id"
        const val KEY_URI = "uri"
        const val KEY_TITLE = "title"
    }
}
