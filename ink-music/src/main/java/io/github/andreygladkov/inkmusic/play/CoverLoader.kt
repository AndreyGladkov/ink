package io.github.andreygladkov.inkmusic.play

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaMetadata
import io.github.andreygladkov.ink.eink.Dither
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Turns a track's picture, embedded or from its folder, into a black and white bitmap that fits [sizePx]. A new
 * request drops the result of an older one, so a slow cover never shows over the next track.
 */
class CoverLoader(private val context: Context, private val sizePx: Int, private val onLoaded: (Bitmap?) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var shown: Any? = null

    fun load(metadata: MediaMetadata) {
        val data = metadata.artworkData
        val uri = metadata.artworkUri
        val key: Any? = data?.contentHashCode() ?: uri
        if (key == shown) return
        shown = key
        if (key == null) return onLoaded(null)
        worker.execute {
            val cover = runCatching { decode(data, uri)?.let(::dither) }.getOrNull()
            main.post { if (shown == key) onLoaded(cover) }
        }
    }

    private fun decode(data: ByteArray?, uri: Uri?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read(data, uri, bounds)
        val largest = max(bounds.outWidth, bounds.outHeight)
        if (largest <= 0) return null
        var sample = 1
        while (largest / (sample * 2) >= sizePx) sample *= 2
        return read(data, uri, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun read(data: ByteArray?, uri: Uri?, options: BitmapFactory.Options): Bitmap? =
        if (data != null) BitmapFactory.decodeByteArray(data, 0, data.size, options)
        else uri?.let { context.contentResolver.openInputStream(it)?.use { input -> BitmapFactory.decodeStream(input, null, options) } }

    private fun dither(source: Bitmap): Bitmap {
        val scale = sizePx.toFloat() / max(source.width, source.height)
        return Dither.bitmap(source, (source.width * scale).roundToInt().coerceAtLeast(1), (source.height * scale).roundToInt().coerceAtLeast(1))
    }

    private companion object {
        val worker = Executors.newSingleThreadExecutor()
    }
}
