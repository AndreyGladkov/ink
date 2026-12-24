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
 * Turns a track's picture, embedded or from its folder, into a black and white bitmap that fits [sizePx] or, on a small screen, the size asked for with [fit]. A new
 * request drops the result of an older one, so a slow cover never shows over the next track.
 */
class CoverLoader(private val context: Context, private var sizePx: Int, private val onLoaded: (Bitmap?) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var shown: Any? = null
    private var metadata = MediaMetadata.EMPTY

    fun load(metadata: MediaMetadata) {
        this.metadata = metadata
        val data = metadata.artworkData
        val uri = metadata.artworkUri
        val picture: Any? = data?.contentHashCode() ?: uri
        val key = picture?.let { it to sizePx }
        if (key == shown) return
        shown = key
        if (key == null) return onLoaded(null)
        val size = sizePx
        worker.execute {
            val cover = runCatching { decode(data, uri, size)?.let { dither(it, size) } }.getOrNull()
            main.post { if (shown == key) onLoaded(cover) }
        }
    }

    fun fit(sizePx: Int) {
        if (sizePx <= 0 || sizePx == this.sizePx) return
        this.sizePx = sizePx
        load(metadata)
    }

    private fun decode(data: ByteArray?, uri: Uri?, sizePx: Int): Bitmap? {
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

    private fun dither(source: Bitmap, sizePx: Int): Bitmap {
        val scale = sizePx.toFloat() / max(source.width, source.height)
        return Dither.bitmap(source, (source.width * scale).roundToInt().coerceAtLeast(1), (source.height * scale).roundToInt().coerceAtLeast(1))
    }

    private companion object {
        val worker = Executors.newSingleThreadExecutor()
    }
}
