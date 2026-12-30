package io.github.andreygladkov.inkchats.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Size
import android.view.View
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.BubbleView
import kotlin.math.min
import kotlin.math.roundToInt

/** Its size follows from the picture's own, so a page is laid out before the picture has come. */
class PhotoPreview(context: Context, private val photo: Picture, private val maxHeightDp: Float = MAX_HEIGHT_DP, private val isFramed: Boolean = true,
    private val onShown: () -> Unit = {}) : View(context), BubbleMedia {
    private val style = InkStyle.of(context)
    private val density = resources.displayMetrics.density
    private val borderPx = density.roundToInt().coerceAtLeast(1)
    private val paint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
    }
    private var bitmap: Bitmap? = null
    override var isHighlighted = false
        set(value) {
            field = value
            invalidate()
        }
    override var maxWidthPx = Int.MAX_VALUE

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val offered = MeasureSpec.getSize(widthMeasureSpec).takeIf { MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED } ?: resources.displayMetrics.widthPixels
        val inner = Pictures.fit(photo.width, photo.height, min(offered, maxWidthPx) - 2 * borderPx, (maxHeightDp * density).roundToInt())
        setMeasuredDimension(inner.width + 2 * borderPx, inner.height + 2 * borderPx)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val inner = Size(w - 2 * borderPx, h - 2 * borderPx)
        if (photo.preview.state != FileState.READY || inner.width <= 0 || inner.height <= 0) return
        Pictures.load(photo.preview.path, inner) {
            if (it == null || width != w || height != h) return@load
            bitmap = it
            invalidate()
            onShown()
        }
    }

    override fun onDraw(canvas: Canvas) {
        paint.color = if (isFramed) style.foreground else style.background
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.color = style.background
        canvas.drawRect(borderPx.toFloat(), borderPx.toFloat(), (width - borderPx).toFloat(), (height - borderPx).toFloat(), paint)
        bitmap?.let { canvas.drawBitmap(it, borderPx.toFloat(), borderPx.toFloat(), paint) }
        if (isHighlighted) drawFrame(canvas, BubbleView.highlightPx(density).toFloat())
    }

    private fun drawFrame(canvas: Canvas, thickness: Float) {
        paint.color = style.foreground
        val right = width.toFloat()
        val bottom = height.toFloat()
        canvas.drawRect(0f, 0f, right, thickness, paint)
        canvas.drawRect(0f, bottom - thickness, right, bottom, paint)
        canvas.drawRect(0f, 0f, thickness, bottom, paint)
        canvas.drawRect(right - thickness, 0f, right, bottom, paint)
    }

    private companion object {
        const val MAX_HEIGHT_DP = 240f
    }
}
