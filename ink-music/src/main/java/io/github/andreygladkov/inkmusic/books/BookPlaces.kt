package io.github.andreygladkov.inkmusic.books

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.inkmusic.library.Tags
import org.json.JSONObject

class BookPlaces(private val context: Context) {
    data class Place(val chapter: String, val positionMs: Long, val speed: Float, val isFinished: Boolean)

    sealed interface Status {
        data object New : Status
        data object Finished : Status

        data class Listening(val chapter: Int, val chapters: Int, val percent: Int?) : Status
    }

    fun of(book: String): Place? = places().optJSONObject(book)?.let {
        Place(it.getString(KEY_CHAPTER), it.optLong(KEY_POSITION), it.optDouble(KEY_SPEED, 1.0).toFloat(), it.optBoolean(KEY_FINISHED))
    }

    /** Called as a book plays; a book played to its end is finished, and starts over the next time. */
    fun save(player: Player) {
        val isFinished = player.playbackState == Player.STATE_ENDED && !player.hasNextMediaItem()
        save(player.currentMediaItem?.mediaId, if (isFinished) 0 else player.currentPosition, player.playbackParameters.speed, isFinished)
    }

    /**
     * By the time a new queue is reported, the player no longer knows where in the book it was left. A book left at
     * the end of its last chapter was already saved as finished.
     */
    @OptIn(UnstableApi::class)
    fun saveLeft(left: Player.PositionInfo, speed: Float) {
        val id = left.mediaItem?.mediaId
        val book = Book.bookOf(id) ?: return
        if (of(book)?.let { it.isFinished && it.chapter == Book.chapterOf(id) } == true) return
        save(id, left.positionMs, speed, false)
    }

    private fun save(id: String?, positionMs: Long, speed: Float, isFinished: Boolean) {
        val book = Book.bookOf(id) ?: return
        val chapter = Book.chapterOf(id) ?: return
        val place = JSONObject()
            .put(KEY_CHAPTER, chapter)
            .put(KEY_POSITION, positionMs.coerceAtLeast(0))
            .put(KEY_SPEED, speed.toDouble())
            .put(KEY_FINISHED, isFinished)
        write(places().put(book, place))
    }

    fun status(book: Book, tags: Map<String, Tags>): Status {
        val place = of(book.path) ?: return Status.New
        if (place.isFinished) return Status.Finished
        val index = book.chapters.indexOfFirst { it.path == place.chapter }.takeIf { it >= 0 } ?: return Status.New
        val lengths = book.chapters.map { tags[it.path]?.durationMs }
        val percent = if (lengths.any { it == null || it <= 0 }) null else {
            val done = lengths.take(index).sumOf { it!! } + place.positionMs
            (done * 100 / lengths.sumOf { it!! }).toInt().coerceIn(0, 100)
        }
        return Status.Listening(index + 1, book.chapters.size, percent)
    }

    private fun places() = runCatching { JSONObject(context.inkPrefs().getString(PREF_PLACES, null) ?: "{}") }.getOrDefault(JSONObject())

    private fun write(places: JSONObject) = context.inkPrefs().edit { putString(PREF_PLACES, places.toString()) }

    private companion object {
        const val PREF_PLACES = "book_places"
        const val KEY_CHAPTER = "chapter"
        const val KEY_POSITION = "position_ms"
        const val KEY_SPEED = "speed"
        const val KEY_FINISHED = "finished"
    }
}
