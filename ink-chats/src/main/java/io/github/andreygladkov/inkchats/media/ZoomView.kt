package io.github.andreygladkov.inkchats.media

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Size
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/** A photo as large as fits. A tap brings a part of it closer and another takes it back; a swipe moves by a step, as smooth dragging would leave trails. */
class ZoomView(context: Context) : View(context) {
    private val paint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
    }
    private val slop = ViewConfiguration.get(context).scaledTouchSlop * 2
    private var path = ""
    private var source = Size(0, 0)
    private var bitmap: Bitmap? = null
    private var downX = 0f
    private var downY = 0f
    var onFailed: () -> Unit = {}
    var onShown: () -> Unit = {}

    var part = Part.WHOLE
        private set(value) {
            if (value == field) return
            field = value
            load()
        }

    fun show(path: String, width: Int, height: Int) {
        this.path = path
        source = Size(width, height)
        load()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = load()

    private fun load() {
        if (path.isEmpty() || width == 0 || height == 0) return
        val wanted = part
        Pictures.load(path, Pictures.fit(source.width, source.height, width, height), wanted) {
            if (wanted != part) return@load
            if (it == null) return@load onFailed()
            bitmap = it
            invalidate()
            onShown()
        }
    }

    override fun onDraw(canvas: Canvas) {
        bitmap?.let { canvas.drawBitmap(it, ((width - it.width) / 2).toFloat(), ((height - it.height) / 2).toFloat(), paint) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (maxOf(abs(dx), abs(dy)) < slop) toggle(event.x, event.y) else if (part != Part.WHOLE) part = part.moved(step(dx), step(dy))
            }
        }
        return true
    }

    private fun step(by: Float) = if (abs(by) < slop) 0f else if (by < 0) STEP else -STEP

    private fun toggle(x: Float, y: Float) {
        val shown = bitmap ?: return
        part = if (part != Part.WHOLE) Part.WHOLE
        else Part.around((x - (width - shown.width) / 2) / shown.width, (y - (height - shown.height) / 2) / shown.height, ZOOMED_SIDE)
    }

    private companion object {
        const val ZOOMED_SIDE = 0.4f
        const val STEP = 0.7f
    }
}
