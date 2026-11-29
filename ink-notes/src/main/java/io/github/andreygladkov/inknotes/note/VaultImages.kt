package io.github.andreygladkov.inknotes.note

import android.graphics.Bitmap
import android.graphics.Color
import io.github.andreygladkov.inknotes.note.render.ImageLoader
import io.github.andreygladkov.inknotes.note.render.LoadedImage
import io.github.andreygladkov.inknotes.vault.Listing
import io.github.andreygladkov.inknotes.vault.VaultTree

class VaultImages(
    private val tree: VaultTree,
    private val listing: Listing?,
    private val folder: String,
    private val maxWidth: Int,
    private val maxHeight: Int,
) : ImageLoader {
    override fun load(target: String): LoadedImage? = runCatching {
        val attachment = listing?.attachment(target, folder) ?: return null
        val bitmap = tree.decode(attachment.documentId, maxWidth, maxHeight) ?: return null
        LoadedImage(grey(bitmap), attachment.documentId)
    }.getOrNull()

    companion object {
        fun grey(bitmap: Bitmap): Bitmap {
            val target = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true).also { bitmap.recycle() }
            val row = IntArray(target.width)
            for (y in 0 until target.height) {
                target.getPixels(row, 0, target.width, 0, y, target.width, 1)
                for (x in row.indices) {
                    val pixel = row[x]
                    val luma = (Color.red(pixel) * RED + Color.green(pixel) * GREEN + Color.blue(pixel) * BLUE) / 1000
                    row[x] = Color.argb(Color.alpha(pixel), luma, luma, luma)
                }
                target.setPixels(row, 0, target.width, 0, y, target.width, 1)
            }
            return target
        }

        private const val RED = 299
        private const val GREEN = 587
        private const val BLUE = 114
    }
}
