package io.github.andreygladkov.inknotes.note.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.roundToInt

class NotePageView(context: Context) : View(context) {
    private val typography = Typography.of(context)
    var onSized: ((width: Int, height: Int) -> Unit)? = null
    var onHit: ((Hit) -> Unit)? = null
    var onFlip: ((delta: Int) -> Unit)? = null

    private var layout: NoteLayout? = null
    private var page: Page? = null
    private val swipeSlop = ViewConfiguration.get(context).scaledTouchSlop * 3
    private var downX = 0f
    private var downY = 0f
    private val line = Paint().apply {
        isAntiAlias = false
        color = typography.foreground
    }

    init {
        val margin = (MARGIN_DP * resources.displayMetrics.density).roundToInt()
        setPadding(margin, margin, margin, margin)
    }

    val contentWidth: Int get() = width - paddingLeft - paddingRight
    val contentHeight: Int get() = height - paddingTop - paddingBottom

    fun show(layout: NoteLayout, index: Int) {
        this.layout = layout
        page = layout.pages.getOrNull(index)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (contentWidth > 0 && contentHeight > 0) onSized?.invoke(contentWidth, contentHeight)
    }

    override fun onDraw(canvas: Canvas) {
        val layout = layout ?: return
        val page = page ?: return
        canvas.withTranslation(paddingLeft.toFloat(), paddingTop.toFloat()) {
            drawContainers(this, layout, page)
            for (slice in page.slices) {
                withTranslation(slice.piece.left.toFloat(), slice.contentTop.toFloat()) { slice.piece.draw(this, slice.from, slice.to) }
            }
        }
    }

    private class Run(val container: Container, val depth: Int, val slices: MutableList<Slice>)

    private fun drawContainers(canvas: Canvas, layout: NoteLayout, page: Page) {
        val runs = LinkedHashMap<Int, Run>()
        for (slice in page.slices) {
            slice.piece.block.containers.forEachIndexed { depth, container ->
                runs.getOrPut(container.id) { Run(container, depth, mutableListOf()) }.slices += slice
            }
        }
        val linePx = typography.linePx.toFloat()
        for (run in runs.values) {
            val first = run.slices.first()
            val last = run.slices.last()
            val containers = first.piece.block.containers
            val left = layout.leftOf(containers, run.depth).toFloat()
            when (run.container.kind) {
                Container.Kind.QUOTE -> canvas.drawRect(left, first.top.toFloat(), left + linePx, last.bottom.toFloat(), line)
                Container.Kind.LIST -> Unit
                Container.Kind.FRAME -> {
                    val right = layout.rightOf(containers, run.depth).toFloat()
                    val opens = first.from == 0 && first.piece.opens.any { it.id == run.container.id }
                    val closes = last.to == last.piece.lineCount && last.piece.closes.any { it.id == run.container.id }
                    val top = first.top + if (opens) outerFrames(containers, first.piece.opens, run.depth) * typography.framePadding else 0
                    val bottom = last.bottom - if (closes) outerFrames(last.piece.block.containers, last.piece.closes, run.depth) * typography.framePadding else 0
                    if (opens) canvas.drawRect(left, top.toFloat(), right, top + linePx, line)
                    if (closes) canvas.drawRect(left, bottom - linePx, right, bottom.toFloat(), line)
                    canvas.drawRect(left, top.toFloat(), left + linePx, bottom.toFloat(), line)
                    canvas.drawRect(right - linePx, top.toFloat(), right, bottom.toFloat(), line)
                }
            }
        }
    }

    private fun outerFrames(containers: List<Container>, changed: List<Container>, depth: Int): Int =
        containers.take(depth).count { container -> container.kind == Container.Kind.FRAME && changed.any { it.id == container.id } }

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
                when {
                    abs(dx) > swipeSlop && abs(dx) > abs(dy) -> onFlip?.invoke(if (dx < 0) 1 else -1)
                    abs(dy) > swipeSlop -> onFlip?.invoke(if (dy < 0) 1 else -1)
                    abs(dx) < swipeSlop -> tap(event.x, event.y)
                }
            }
        }
        return true
    }

    private fun tap(x: Float, y: Float) {
        val hit = hitAt(x.roundToInt() - paddingLeft, y.roundToInt() - paddingTop)
        when {
            hit != null -> onHit?.invoke(hit)
            x < width / 3f -> onFlip?.invoke(-1)
            x > width * 2f / 3f -> onFlip?.invoke(1)
        }
    }

    private fun hitAt(x: Int, y: Int): Hit? {
        val slice = page?.slices?.firstOrNull { y >= it.top + it.padTop && y < it.bottom - it.padBottom } ?: return null
        return slice.piece.hit(x - slice.piece.left, y - slice.contentTop)
    }

    private companion object {
        const val MARGIN_DP = 16f
    }
}
