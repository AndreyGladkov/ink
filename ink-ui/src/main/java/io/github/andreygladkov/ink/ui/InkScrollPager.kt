package io.github.andreygladkov.ink.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/**
 * The page row of a screen that scrolls, such as a form whose fields must keep their state: the same places as a
 * paged list's row, with the page buttons moving [scroll] a screen at a time.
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

    init {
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

    private val page get() = scroll.height.takeIf { it > 0 }?.let { (scroll.scrollY + it / 2) / it } ?: 0

    private val pageCount: Int get() {
        val height = scroll.height.takeIf { it > 0 } ?: return 1
        val content = scroll.getChildAt(0)?.height ?: 0
        return ((content + height - 1) / height).coerceAtLeast(1)
    }

    private fun turn(by: Int) {
        val content = scroll.getChildAt(0)?.height ?: return
        val target = (scroll.scrollY + by * scroll.height).coerceIn(0, (content - scroll.height).coerceAtLeast(0))
        scroll.scrollTo(0, target)
        A9Panel.onPageFlipped(context)
    }

    private fun update() {
        val count = pageCount
        val shown = if (scroll.canScrollVertically(1)) page else count - 1
        label.text = if (count > 1) context.getString(R.string.page_of, shown + 1, count) else ""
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
