package io.github.andreygladkov.inkgallery.media

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.Size
import androidx.core.graphics.createBitmap
import io.github.andreygladkov.inkgallery.Background
import kotlin.math.max

/** Thumbnails cut to their cell where each picture's detail is, from the system's own thumbnail store. */
object Thumbnails {
    private const val CACHE_BYTES = 32 * 1024 * 1024
    private val main = Handler(Looper.getMainLooper())
    private val waiting = HashMap<String, MutableList<(Bitmap) -> Unit>>()
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun cached(photo: Item, widthPx: Int, heightPx: Int): Bitmap? = cache.get(key(photo, widthPx, heightPx))

    fun clear() = cache.evictAll()

    /** Calls [onLoaded] on the main thread, unless the picture cannot be read. */
    fun load(resolver: ContentResolver, photo: Item, widthPx: Int, heightPx: Int, onLoaded: (Bitmap) -> Unit = {}) {
        val key = key(photo, widthPx, heightPx)
        cache.get(key)?.let { return onLoaded(it) }
        val pending = waiting[key]
        if (pending != null) {
            pending += onLoaded
            return
        }
        waiting[key] = mutableListOf(onLoaded)
        Background.thumbnails.execute {
            val cut = runCatching { cut(resolver, photo, widthPx, heightPx) }.getOrNull()
            main.post {
                val callbacks = waiting.remove(key).orEmpty()
                if (cut == null) return@post
                cache.put(key, cut)
                callbacks.forEach { it(cut) }
            }
        }
    }

    private fun cut(resolver: ContentResolver, photo: Item, widthPx: Int, heightPx: Int): Bitmap {
        // The system fits its thumbnail inside the requested size, so asking for twice the cell's long side keeps
        // the short side of a wide picture from being enlarged.
        val asked = max(widthPx, heightPx) * 2
        val thumbnail = resolver.loadThumbnail(photo.uri, Size(asked, asked), null)
        val width = thumbnail.width
        val height = thumbnail.height
        val pixels = IntArray(width * height).also { thumbnail.getPixels(it, 0, width, 0, 0, width, height) }
        val crop = ThumbnailCrop.rect(pixels, width, height, widthPx, heightPx)
        return createBitmap(widthPx, heightPx).also {
            Canvas(it).drawBitmap(thumbnail, crop, Rect(0, 0, widthPx, heightPx), Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }

    private fun key(photo: Item, widthPx: Int, heightPx: Int) = "${photo.uri}@${widthPx}x$heightPx"
}
