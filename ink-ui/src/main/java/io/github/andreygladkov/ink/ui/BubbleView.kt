package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.text.style.URLSpan
import android.view.MotionEvent
import kotlin.math.roundToInt

class BubbleView(context: Context, borderDp: Float) : InkTextView(context) {
    private val density = resources.displayMetrics.density
    private val borderPx = (borderDp * density).roundToInt().coerceAtLeast(1)
    private val fill = Paint().apply { isAntiAlias = false }
    private var tap: PointF? = null

    /** Drawn into the padding, so selecting a message never moves anything on the page. */
    var isHighlighted = false
        set(value) {
            field = value
            invalidate()
        }

    init {
        val horizontal = (PADDING_H_DP * density).roundToInt() + borderPx
        val vertical = (PADDING_V_DP * density).roundToInt() + borderPx
        setPadding(horizontal, vertical, horizontal, vertical)
        setOnClickListener { openTappedLink() }
        isClickable = hasLinks()
    }

    override fun setText(text: CharSequence?, type: BufferType?) {
        super.setText(withOwnUnderlines(text), type)
        isClickable = hasLinks()
    }

    private fun withOwnUnderlines(text: CharSequence?): CharSequence? {
        val links = (text as? Spanned)?.getSpans(0, text.length, URLSpan::class.java).orEmpty()
        if (links.isEmpty()) return text
        return SpannableString(text).apply {
            links.forEach { link ->
                val start = getSpanStart(link)
                val end = getSpanEnd(link)
                removeSpan(link)
                setSpan(PlainLink(link.url), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    /** The framework's own underline comes out antialiased, and so grey, on any paint. */
    private class PlainLink(url: String) : URLSpan(url) {
        override fun updateDrawState(paint: TextPaint) = Unit
    }

    private fun drawUnderlines(canvas: Canvas) {
        val layout = layout ?: return
        val spanned = text as? Spanned ?: return
        val thickness = density.roundToInt().coerceAtLeast(1)
        fill.color = style.foreground
        for (link in spanned.getSpans(0, spanned.length, ClickableSpan::class.java)) {
            val start = spanned.getSpanStart(link)
            val end = spanned.getSpanEnd(link)
            for (line in layout.getLineForOffset(start)..layout.getLineForOffset(end)) {
                val from = if (start > layout.getLineStart(line)) layout.getPrimaryHorizontal(start) else layout.getLineLeft(line)
                val to = if (end < layout.getLineEnd(line)) layout.getPrimaryHorizontal(end) else layout.getLineRight(line)
                val left = totalPaddingLeft + minOf(from, to).roundToInt()
                val right = totalPaddingLeft + maxOf(from, to).roundToInt()
                val top = totalPaddingTop + layout.getLineBaseline(line) + thickness
                canvas.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), (top + thickness).toFloat(), fill)
            }
        }
    }

    private fun hasLinks(): Boolean {
        val spanned = text as? Spanned ?: return false
        return spanned.getSpans(0, spanned.length, ClickableSpan::class.java).isNotEmpty()
    }

    /**
     * LinkMovementMethod would also open a link when the press was a long one that selects the message,
     * so a tap is matched to a link here instead, and only a plain click opens it. A click that did not
     * come from a fresh tap (accessibility, keys) opens nothing: TalkBack offers the links in its own menu.
     */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> tap = PointF(event.x, event.y)
            MotionEvent.ACTION_CANCEL -> tap = null
        }
        return super.onTouchEvent(event)
    }

    override fun performLongClick(): Boolean {
        tap = null
        return super.performLongClick()
    }

    private fun openTappedLink() {
        val point = tap ?: return
        tap = null
        linkAt(point.x, point.y)?.onClick(this)
    }

    private fun linkAt(x: Float, y: Float): ClickableSpan? {
        val layout = layout ?: return null
        val spanned = text as? Spanned ?: return null
        val layoutX = x - totalPaddingLeft + scrollX
        val layoutY = y - totalPaddingTop + scrollY
        if (layoutY < 0 || layoutY >= layout.height) return null
        val line = layout.getLineForVertical(layoutY.toInt())
        if (layoutX < layout.getLineLeft(line) || layoutX > layout.getLineRight(line)) return null
        var index = layout.getOffsetForHorizontal(line, layoutX)
        if (index > layout.getLineStart(line) && layout.getPrimaryHorizontal(index) > layoutX) index--
        return spanned.getSpans(index, index + 1, ClickableSpan::class.java).firstOrNull()
    }

    override fun onDraw(canvas: Canvas) {
        val radius = style.cornerRadiusDp * density
        val b = (if (isHighlighted) highlightPx(density) else borderPx).toFloat()
        fill.color = style.foreground
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fill)
        fill.color = style.background
        val inner = (radius - b).coerceAtLeast(0f)
        canvas.drawRoundRect(b, b, width - b, height - b, inner, inner, fill)
        super.onDraw(canvas)
        drawUnderlines(canvas)
    }

    companion object {
        private const val PADDING_H_DP = 10f
        private const val PADDING_V_DP = 8f
        private const val HIGHLIGHT_DP = 3f

        fun highlightPx(density: Float) = (HIGHLIGHT_DP * density).roundToInt()
    }
}
