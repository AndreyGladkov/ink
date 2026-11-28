package io.github.andreygladkov.inknotes.note

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inknotes.vault.Vault
import java.util.concurrent.Executors

class ImageActivity : Activity() {
    private lateinit var image: FittedImage

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        image = FittedImage(this)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@ImageActivity, intent.getStringExtra(EXTRA_TITLE).orEmpty(), ::finish))
            addView(image, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        val tree = Vault(this).tree ?: return finish()
        val documentId = intent.getStringExtra(EXTRA_DOCUMENT) ?: return finish()
        val metrics = resources.displayMetrics
        worker.execute {
            val bitmap = runCatching { tree.decode(documentId, metrics.widthPixels, metrics.heightPixels)?.let(VaultImages::grey) }.getOrNull()
            runOnUiThread { if (!isDestroyed) if (bitmap == null) finish() else image.bitmap = bitmap }
        }
    }

    private class FittedImage(context: Context) : View(context) {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val bounds = RectF()

        var bitmap: Bitmap? = null
            set(value) {
                field = value
                invalidate()
            }

        override fun onDraw(canvas: Canvas) {
            val bitmap = bitmap ?: return
            val scale = minOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
            val drawnWidth = bitmap.width * scale
            val drawnHeight = bitmap.height * scale
            val left = (width - drawnWidth) / 2
            val top = (height - drawnHeight) / 2
            bounds.set(left, top, left + drawnWidth, top + drawnHeight)
            canvas.drawBitmap(bitmap, null, bounds, paint)
        }
    }

    companion object {
        private const val EXTRA_DOCUMENT = "document"
        private const val EXTRA_TITLE = "title"
        private val worker = Executors.newSingleThreadExecutor()

        fun intent(context: Context, documentId: String, title: String): Intent =
            Intent(context, ImageActivity::class.java).putExtra(EXTRA_DOCUMENT, documentId).putExtra(EXTRA_TITLE, title)
    }
}
