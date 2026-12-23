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
import android.widget.TextView
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/**
 * The page row of a screen that scrolls, such as a form whose fields must keep their state: the same places as a
 * paged list's row, with the page buttons moving [scroll] a page at a time. A page of a form ends before the field it
 * would cut, and what lies below that end is covered, so each field is seen whole on one page. Text longer than a
 * page goes on from page to page by whole lines.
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

    /** While something is typed the scroll follows it, wherever that leaves the page; the page buttons end that. */
    private var followsFocus = true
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
        scroll.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) followsFocus = true
            update()
        }
    }

    fun addStart(view: View) = start.addView(view)

    fun addEnd(view: View) = end.addView(view)

    private val maxScroll get() = ((scroll.getChildAt(0)?.height ?: 0) - scroll.height).coerceAtLeast(0)

    /** Where each page starts when turned from the top, so the number shown matches the pages the buttons turn. */
    private fun pageStarts(): List<Int> {
        if (scroll.height <= 0) return listOf(0)
        val fields = shownFields()
        val form = scroll.getChildAt(0) ?: return listOf(0)
        val end = fields.lastOrNull()?.bottom ?: form.height
        val starts = mutableListOf(0)
        while (starts.last() + scroll.height < end) starts += pageFrom(starts.last()).next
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
     * A page ends before the first field it would cut, taking a section's title along with it. Any field taller
     * than the page but text, or a form of a single view, turns a whole screen.
     */
    private fun pageFrom(from: Int): Page {
        val end = from + scroll.height
        val whole = Page(end, end)
        val fields = shownFields()
        val cut = fields.indexOfFirst { it.bottom > end }.takeIf { it >= 0 } ?: return whole
        lastWholeLine(fields[cut], from, end)?.let { return Page(it, it) }
        var first = cut
        while (first > 0 && (fields[first - 1].view.keepsWithNext || fields[first].view.keepsWithPrevious)) first--
        return pageStartAt(fields, first).takeIf { it > from }?.let { Page(fields[first].top, it) } ?: whole
    }

    /** Where text longer than a page breaks before [end], or null when it is not such text or would barely begin. */
    private fun lastWholeLine(field: Field, from: Int, end: Int): Int? {
        val text = field.view as? TextView ?: return null
        val layout = text.layout ?: return null
        if (!field.isTallerThanPage) return null
        val top = field.top + text.totalPaddingTop
        val last = (0 until layout.lineCount - 1).lastOrNull { top + layout.getLineBottom(it) <= end } ?: return null
        if (field.top >= from && last + 1 < MIN_LINES) return null
        return (top + layout.getLineBottom(last)).takeIf { it > from }
    }

    private fun previousStart(from: Int): Int {
        val whole = (from - scroll.height).coerceAtLeast(0)
        val fields = shownFields()
        if (fields.any { it.view is TextView && it.isTallerThanPage && it.top < from && it.bottom > whole }) return pageStarts().last { it < from || it == 0 }
        val first = fields.indices.firstOrNull { fields[it].top >= whole && (it == 0 || !fields[it - 1].view.keepsWithNext && !fields[it].view.keepsWithPrevious) }
        return first?.let { pageStartAt(fields, it) }?.takeIf { it < from } ?: whole
    }

    /**
     * A page opens with the room the form has above its first field, where the field before is covered. A section's
     * title brings its own room.
     */
    private fun pageStartAt(fields: List<Field>, index: Int): Int {
        val room = if (fields[index].view.keepsWithNext) 0 else fields.first().top
        return (fields[index].top - room).coerceAtLeast(0)
    }

    private fun cutAbove(from: Int): Int {
        val fields = shownFields()
        val first = fields.indexOfFirst { it.top >= from }
        if (first > 0 && fields[first].isUnderTitle(fields[first - 1])) return fields.getOrNull(first + 1)?.let { it.top - from } ?: 0
        val before = fields.getOrNull(first - 1)?.takeIf { it.bottom > from } ?: return 0
        val room = fields[first].top - from
        val goesOn = before.isTallerThanPage && room > fields.first().top
        return if (goesOn || followsFocus && before.view.hasFocus()) 0 else room
    }

    private fun coverBelow(from: Int): Int {
        val end = pageFrom(from).end
        val fields = shownFields()
        if (fields.isEmpty() || end >= from + scroll.height) return Int.MAX_VALUE
        val typed = fields.find { it.view.hasFocus() }?.takeIf { followsFocus && !(it.view is TextView && it.isTallerThanPage) }
        if (typed != null && typed.bottom > end && typed.top < from + scroll.height) return Int.MAX_VALUE
        return end - from
    }

    /** [end] is where what is shown stops, and [next] where the next page starts, which may repeat some room above its first field. */
    private class Page(val end: Int, val next: Int)

    private class Field(val view: View, val top: Int)

    /** The line under a section's title, which means nothing once the title is out of view. */
    private fun Field.isUnderTitle(before: Field) = view.keepsWithNext && before.view.keepsWithNext

    private val Field.bottom get() = top + view.height

    private val Field.isTallerThanPage get() = view.height > scroll.height

    private fun shownFields(): List<Field> = (scroll.getChildAt(0) as? ViewGroup)?.let { fieldsOf(it, 0) }.orEmpty()

    private fun fieldsOf(group: ViewGroup, top: Int): List<Field> = (0 until group.childCount).map(group::getChildAt).filter { it.visibility != GONE }
        .flatMap { if (it is InkFormGroup) fieldsOf(it, top + it.top) else listOf(Field(it, top + it.top)) }

    private fun turn(by: Int) {
        if (scroll.getChildAt(0) == null) return
        followsFocus = false
        val target = if (by > 0) pageFrom(scroll.scrollY).next else previousStart(scroll.scrollY)
        scroll.scrollTo(0, target.coerceIn(0, maxScroll))
        A9Panel.onPageFlipped(context)
    }

    private fun update() {
        val starts = pageStarts()
        makeRoomForTheLastPage(starts)
        val covered = coverBelow(scroll.scrollY)
        val above = cutAbove(scroll.scrollY)
        if (covered != coverTop || above != coverAbove) {
            coverTop = covered
            coverAbove = above
            scroll.invalidate()
        }
        val hasNext = scroll.canScrollVertically(1) && (shownFields().isEmpty() || scroll.scrollY < starts.last())
        val shown = if (hasNext) starts.indexOfLast { it <= scroll.scrollY }.coerceAtLeast(0) else starts.size - 1
        label.text = if (starts.size > 1) context.getString(R.string.page_of, shown + 1, starts.size) else ""
        prev.visibility = if (scroll.canScrollVertically(-1)) VISIBLE else INVISIBLE
        next.visibility = if (hasNext) VISIBLE else INVISIBLE
    }

    private fun pageButton(icon: Int, description: Int, by: Int) = iconButton(context, icon, context.getString(description)).apply {
        iconSizeDp = InkPagedList.PAGE_ICON_DP
        minWidth = minHeight
        visibility = INVISIBLE
        setOnClickListener { turn(by) }
    }

    private companion object {
        /** Fewer lines than this at the foot of a page are not worth starting a long text there. */
        const val MIN_LINES = 3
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
