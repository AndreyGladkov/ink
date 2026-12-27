package io.github.andreygladkov.inkchats.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.Size
import io.github.andreygladkov.ink.eink.Dither
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Pictures in the panel's own two colors, made off the main thread. */
object Pictures {
    private const val CACHE_BYTES = 8 * 1024 * 1024
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun fit(width: Int, height: Int, maxWidth: Int, maxHeight: Int): Size {
        if (width <= 0 || height <= 0) return Size(0, 0)
        val scale = min(maxWidth.toFloat() / width, maxHeight.toFloat() / height)
        return Size(max(1, (width * scale).roundToInt()), max(1, (height * scale).roundToInt()))
    }

    /** The whole picture at [size], or the [part] of it given in fractions of its sides; null when it cannot be read. */
    fun load(path: String, size: Size, part: Part = Part.WHOLE, onLoaded: (Bitmap?) -> Unit) {
        val key = "$path:$size:$part"
        cache.get(key)?.let { return onLoaded(it) }
        executor.execute {
            val bitmap = runCatching { decode(path, size, part) }.getOrNull()
            if (bitmap != null) cache.put(key, bitmap)
            main.post { onLoaded(bitmap) }
        }
    }

    private fun decode(path: String, size: Size, part: Part): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth * part.side / (sample * 2) >= size.width) sample *= 2
        val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val area = part.of(decoded.width, decoded.height)
        val cut = if (part == Part.WHOLE) decoded else Bitmap.createBitmap(decoded, area.left, area.top, area.width(), area.height())
        return Dither.bitmap(cut, size.width, size.height)
    }
}

/** A piece of a picture with sides [side] of the whole's, its corner at [left] and [top] of them. */
data class Part(val left: Float, val top: Float, val side: Float) {
    fun of(width: Int, height: Int): Rect {
        val x = (left * width).toInt().coerceIn(0, width - 1)
        val y = (top * height).toInt().coerceIn(0, height - 1)
        return Rect(x, y, min(width, x + max(1, (side * width).toInt())), min(height, y + max(1, (side * height).toInt())))
    }

    fun moved(byX: Float, byY: Float) = copy(left = (left + byX * side).coerceIn(0f, 1 - side), top = (top + byY * side).coerceIn(0f, 1 - side))

    companion object {
        val WHOLE = Part(0f, 0f, 1f)

        fun around(x: Float, y: Float, side: Float) = Part((x - side / 2).coerceIn(0f, 1 - side), (y - side / 2).coerceIn(0f, 1 - side), side)
    }
}
