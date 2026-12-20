package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/**
 * The page row of a screen that scrolls, such as a form whose fields must keep their state: the same places as a
 * paged list's row, with the page buttons moving [scroll] a page at a time. A page of a form ends before the field it
 * would cut, and what lies below that end is covered, so each field is seen whole on one page.
 */
class InkScrollPager(context: Context, private val scroll: ScrollView) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val slotWidth = (InkButton.MIN_HEIGHT_DP * density).roundToInt() + VerticalLineDrawable(context).intrinsicWidth
    private val start = LinearLayout(context).apply { minimumWidth = slotWidth }
    private val end = LinearLayout(context).apply { minimumWidth = slotWidth }
    private val prev = pageButton(R.drawable.ic_page_up, R.string.page_prev, -1)
    private val next = pageButton(R.drawable.ic_page_down, R.string.page_next, 1)
    private val label = InkTextView(context).apply {
        gravity = Gravity.CENTER
        textScale = InkStyle.SECONDARY_SCALE
    }

    private val coverPaint = Paint().apply { color = InkStyle.of(context).background }
    private var coverTop = Int.MAX_VALUE
    private var coverAbove = 0
    private val cover = object : Drawable() {
        override fun draw(canvas: Canvas) {
            val shownTop = scroll.scrollY.toFloat()
            val shownBottom = shownTop + scroll.height
            val right = scroll.width.toFloat()
            if (coverTop < scroll.height) canvas.drawRect(0f, shownTop + coverTop, right, shownBottom, coverPaint)
            if (coverAbove > 0) canvas.drawRect(0f, shownTop, right, shownTop + coverAbove, coverPaint)
        }

        override fun setAlpha(alpha: Int) = Unit

        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    init {
        scroll.foreground = cover
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(start, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        addView(prev)
        addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(next)
        addView(end, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> update() }
        scroll.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
    }

    fun addStart(view: View) = start.addView(view)

    fun addEnd(view: View) = end.addView(view)

    private val maxScroll get() = ((scroll.getChildAt(0)?.height ?: 0) - scroll.height).coerceAtLeast(0)

    /** Where each page starts when turned from the top, so the number shown matches the pages the buttons turn. */
    private fun pageStarts(): List<Int> {
        if (scroll.height <= 0) return listOf(0)
        val fields = shownFields()
        val form = scroll.getChildAt(0) ?: return listOf(0)
        val end = fields.lastOrNull()?.let { it.bottom + form.paddingBottom } ?: form.height
        val starts = mutableListOf(0)
        while (starts.last() + scroll.height < end) starts += nextStart(starts.last())
        if (fields.isEmpty()) starts[starts.lastIndex] = starts.last().coerceAtMost(maxScroll)
        return starts
    }

    /** The last page of a form starts where its fields do, so the form is given room under them to scroll that far. */
    private fun makeRoomForTheLastPage(starts: List<Int>) {
        val form = scroll.getChildAt(0) ?: return
        if (shownFields().isEmpty()) return
        val needed = starts.last() + scroll.height
        if (form.minimumHeight != needed) form.post { form.minimumHeight = needed }
    }

    /**
     * A page ends before the first field it would cut, taking a section's title along with it. A field taller than
     * the page, or a form of a single view, turns a whole screen.
     */
    private fun nextStart(from: Int): Int {
        val end = from + scroll.height
        val fields = shownFields()
        val cut = fields.indexOfFirst { it.bottom > end }.takeIf { it >= 0 } ?: return end
        var first = cut
        while (first > 0 && (fields[first - 1].keepsWithNext || fields[first].keepsWithPrevious)) first--
        return pageStartAt(fields, first).takeIf { it > from } ?: end
    }

    private fun previousStart(from: Int): Int {
        val whole = (from - scroll.height).coerceAtLeast(0)
        val fields = shownFields()
        val first = fields.indices.firstOrNull { fields[it].top >= whole && (it == 0 || !fields[it - 1].keepsWithNext && !fields[it].keepsWithPrevious) }
        return first?.let { pageStartAt(fields, it) }?.takeIf { it < from } ?: whole
    }

    /**
     * A page opens with the room the form has above its first field, where the field before is covered. A section's
     * title brings its own room.
     */
    private fun pageStartAt(fields: List<View>, index: Int): Int {
        val room = if (fields[index].keepsWithNext) 0 else fields.first().top
        return (fields[index].top - room).coerceAtLeast(0)
    }

    private fun cutAbove(from: Int): Int {
        val fields = shownFields()
        val first = fields.indexOfFirst { it.top >= from }
        return if (first > 0 && fields[first - 1].bottom > from) fields[first].top - from else 0
    }

    private fun shownFields(): List<View> {
        val form = scroll.getChildAt(0) as? ViewGroup ?: return emptyList()
        return (0 until form.childCount).map(form::getChildAt).filter { it.visibility != GONE }
    }

    private fun turn(by: Int) {
        if (scroll.getChildAt(0) == null) return
        val target = if (by > 0) nextStart(scroll.scrollY) else previousStart(scroll.scrollY)
        scroll.scrollTo(0, target.coerceIn(0, maxScroll))
        A9Panel.onPageFlipped(context)
    }

    private fun update() {
        val starts = pageStarts()
        makeRoomForTheLastPage(starts)
        val covered = (nextStart(scroll.scrollY) - scroll.scrollY).takeIf { shownFields().isNotEmpty() && it < scroll.height } ?: Int.MAX_VALUE
        val above = cutAbove(scroll.scrollY)
        if (covered != coverTop || above != coverAbove) {
            coverTop = covered
            coverAbove = above
            scroll.invalidate()
        }
        val shown = if (scroll.canScrollVertically(1)) starts.indexOfLast { it <= scroll.scrollY }.coerceAtLeast(0) else starts.size - 1
        label.text = if (starts.size > 1) context.getString(R.string.page_of, shown + 1, starts.size) else ""
        prev.visibility = if (scroll.canScrollVertically(-1)) VISIBLE else INVISIBLE
        next.visibility = if (scroll.canScrollVertically(1)) VISIBLE else INVISIBLE
    }

    private fun pageButton(icon: Int, description: Int, by: Int) = iconButton(context, icon, context.getString(description)).apply {
        iconSizeDp = InkPagedList.PAGE_ICON_DP
        minWidth = minHeight
        visibility = INVISIBLE
        setOnClickListener { turn(by) }
    }
}

/** A section's title and line, which a paged form moves to the next page together with the field they head. */
var View.keepsWithNext: Boolean
    get() = getTag(R.id.ink_keeps_with_next) == true
    set(value) = setTag(R.id.ink_keeps_with_next, value)

/** Something opened under a field, such as its picker, which a paged form keeps on the page of that field. */
var View.keepsWithPrevious: Boolean
    get() = getTag(R.id.ink_keeps_with_previous) == true
    set(value) = setTag(R.id.ink_keeps_with_previous, value)
