package io.github.andreygladkov.ink.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import androidx.annotation.DrawableRes
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * With [anchorEnd] the list opens on its last, full page and the up button leads to earlier items, like a chat.
 * Its pages stand on the bottom edge; without [alignEnd] they start at the top and the room left over is below them.
 * Without [insetDividers] the dotted lines run from edge to edge, as between the rows of a grid.
 */
class InkPagedList(
    context: Context,
    private val anchorEnd: Boolean = false,
    private val dividers: Boolean = true,
    insetDividers: Boolean = true,
    private val alignEnd: Boolean = anchorEnd,
) : LinearLayout(context) {
    interface Adapter {
        val count: Int
        fun itemId(position: Int): Long
        fun createView(position: Int): View

        /**
         * The height of every item at [widthPx] when all are alike, so pages are known at once without building each
         * item. [pageHeightPx] lets the items share out a page's height among themselves.
         */
        fun uniformHeight(widthPx: Int, pageHeightPx: Int): Int? = null

        /**
         * Whether the item at [position] takes a share of the room its page leaves, instead of the rows sharing it alike.
         * The last of several pages keeps its rows at their own height.
         */
        fun stretches(position: Int): Boolean = false

        /** Off for rows that read as one text, which would fall apart if they shared out the room their page leaves. */
        val spreads: Boolean get() = true
    }

    var onPageShown: ((firstPosition: Int) -> Unit)? = null

    private val dividerInsetPx = if (insetDividers) (InkButton.PADDING_DP * resources.displayMetrics.density).roundToInt() else 0
    private val scrolls = context.inkPrefs().getBoolean(PREF_SCROLL, false)
    private val scrollList: ListView? = if (scrolls) scrollList(context) else null

    private val dividerPx = if (dividers) DottedDrawable(context).intrinsicHeight else 0
    private val body = LinearLayout(context).apply { orientation = HORIZONTAL }
    private val pageView = PageView(context)
    private val towardsTop = if (anchorEnd) 1 else -1
    private val prev = pagerButton(R.drawable.ic_page_up, R.string.page_prev) { flip(page + towardsTop) }
    private val next = pagerButton(R.drawable.ic_page_down, R.string.page_next) { flip(page - towardsTop) }
    private val startSlot = FooterSlot(context, lineAtEnd = true, prev)
    private val endSlot = FooterSlot(context, lineAtEnd = false, next)
    private var iconWhenNoNumber = 0
    private var label: InkTextView = InkTextView(context).apply {
        gravity = Gravity.CENTER
        textScale = InkStyle.SECONDARY_SCALE
    }
    private val middle = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
    }
    private var footer: LinearLayout? = null
    private val heights = HashMap<Long, Int>()
    private var heightsWidth = -1
    private var adapter: Adapter? = null
    private var breaker: PageLayout? = null
    private var rowsFillPages = false
    private var pendingPosition = 0
    private val measureRest = object : Runnable {
        override fun run() {
            val current = breaker ?: return
            current.measure(BACKGROUND_CHUNK)
            // A pause between small chunks keeps touches and frames from queueing behind the measuring.
            if (current.isComplete) updateFooter() else postDelayed(this, BACKGROUND_PAUSE_MS)
        }
    }

    var page = 0
        private set

    /** How much of a row taller than the page does not fit on it, and how much of that is turned past the top. */
    private var overflowPx = 0
    private var turnedPx = 0
    private var overflowingId: Long? = null

    /** Where to show the same row again: a chat read to the end of its row stays there when the page gets shorter. */
    private val placeInRow get() = if (anchorEnd && turnedPx == overflowPx) Int.MAX_VALUE else turnedPx

    /** Takes the page buttons and number out of the row while its ends hold the actions of a passing mode, such as a selection. */
    var isPagerHidden = false
        set(value) {
            field = value
            label.visibility = if (value) INVISIBLE else VISIBLE
            updateFooter()
        }

    val pageCount: Int
        get() {
            val current = breaker ?: return 1
            if (!current.isComplete) {
                current.measure(Int.MAX_VALUE)
                updateFooter()
            }
            return current.knownPages
        }

    val firstPosition: Int
        get() {
            val list = scrollList ?: return breaker?.start(page) ?: pendingPosition
            return if (list.childCount > 0) list.firstVisiblePosition else pendingPosition
        }

    init {
        orientation = VERTICAL
        body.addView(scrollList ?: pageView, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        if (scrollList == null) addPager()
    }

    fun setAside(view: View, params: LayoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)) {
        body.addView(view, params)
    }

    private fun addPager() {
        middle.addView(label, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        footer = FooterRow(context) { label }.apply {
            addView(startSlot, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
            addView(prev, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            addView(middle, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(next, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            addView(endSlot, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        }.also { addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)) }
    }

    /**
     * Puts [view] at an end of the row with the page buttons, past a short line, so a screen's own way out sits
     * where the thumb already is. A scrolling list gets a row of its own for it.
     */
    fun addFooterView(view: View, atStart: Boolean = false) {
        if (scrollList == null) {
            val params = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
            if (atStart) startSlot.addView(view, 0, params) else endSlot.addView(view, params)
            return
        }
        val row = footerRow()
        row.addView(view, if (atStart) 0 else row.childCount, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }

    /**
     * [centered] stands in the middle of the whole row, not of the room left between the ends, as far as that room allows.
     * A tap on the row's empty room goes to the nearest button up to [REACH_DP] away and at any height in the row,
     * pressing it where it is, so the button's own outline still shows what was hit.
     */
    private class FooterRow(context: Context, private val centered: () -> View) : LinearLayout(context) {
        private val reachPx = REACH_DP * resources.displayMetrics.density
        private val bounds = Rect()
        private var forwardedTo: View? = null

        init {
            orientation = HORIZONTAL
        }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) forwardedTo = nearestMissed(event.x, event.y)
            val target = forwardedTo ?: return super.dispatchTouchEvent(event)
            boundsOf(target)
            val pressed = MotionEvent.obtain(event).apply {
                setLocation(
                    event.x.coerceIn(bounds.left.toFloat(), bounds.right - 1f) - bounds.left,
                    event.y.coerceIn(bounds.top.toFloat(), bounds.bottom - 1f) - bounds.top,
                )
            }
            val handled = target.dispatchTouchEvent(pressed)
            pressed.recycle()
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) forwardedTo = null
            return handled
        }

        /**
         * The shown button nearest to a touch that hit none, or null when one was hit or none is near. A hidden button
         * counts as hit, so a second tap on an arrow that the first tap hid does not press its neighbour.
         */
        private fun nearestMissed(x: Float, y: Float): View? {
            if (buttons(this) { it != GONE }.any { boundsOf(it); bounds.contains(x.toInt(), y.toInt()) }) return null
            var nearest: View? = null
            var nearestGap = Float.MAX_VALUE
            for (button in buttons(this) { it == VISIBLE }) {
                boundsOf(button)
                val gap = maxOf(bounds.left - x, x - bounds.right, 0f)
                if (gap <= reachPx && gap < nearestGap) {
                    nearest = button
                    nearestGap = gap
                }
            }
            return nearest
        }

        private fun buttons(group: ViewGroup, counts: (visibility: Int) -> Boolean): List<View> = (0 until group.childCount).map(group::getChildAt)
            .filter { counts(it.visibility) }
            .flatMap { child ->
                if (child.isClickable && child.isEnabled) listOf(child) else if (child is ViewGroup) buttons(child, counts) else emptyList()
            }

        private fun boundsOf(view: View) {
            bounds.set(0, 0, view.width, view.height)
            offsetDescendantRectToMyCoords(view, bounds)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            val view = centered()
            val room = view.parent as? View ?: return
            val left = ((width - view.width) / 2 - room.left).coerceIn(0, (room.width - view.width).coerceAtLeast(0))
            view.offsetLeftAndRight(left - view.left)
        }
    }

    /**
     * An end of the page row, as wide as a button even while empty, so the page buttons beside it keep their place
     * from screen to screen. A short line sets what it holds apart from the [pageButton] beside it, while there is one.
     */
    private class FooterSlot(context: Context, private val lineAtEnd: Boolean, private val pageButton: View) : LinearLayout(context) {
        private val line = VerticalLineDrawable(context)

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            showDividers = SHOW_DIVIDER_MIDDLE
            dividerDrawable = VerticalLineDrawable(context)
            if (lineAtEnd) setPadding(0, 0, line.intrinsicWidth, 0) else setPadding(line.intrinsicWidth, 0, 0, 0)
            minimumWidth = (InkButton.MIN_HEIGHT_DP * resources.displayMetrics.density).roundToInt() + line.intrinsicWidth
        }

        override fun dispatchDraw(canvas: Canvas) {
            super.dispatchDraw(canvas)
            if (pageButton.visibility != VISIBLE || (0 until childCount).none { getChildAt(it).visibility == VISIBLE }) return
            val left = if (lineAtEnd) width - line.intrinsicWidth else 0
            line.setBounds(left, 0, left + line.intrinsicWidth, height)
            line.draw(canvas)
        }
    }

    /**
     * Makes the page number a button for [onClick], marked by a small [icon] under it, so the row needs no button of
     * its own for a rarely used action. With nothing to number, or in a scrolling list, the icon stays, alone. The icon
     * can be turned off with [PREF_NUMBER_ICON].
     */
    fun setPageNumberAction(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
        val number = InkButton(context).apply {
            text = label.text
            textScale = InkStyle.SECONDARY_SCALE
            isBordered = false
            isFillRounded = true
            this.icon = icon
            iconPosition = InkButton.IconPosition.BOTTOM
            iconSizeDp = NUMBER_ICON_DP
            paddingDp = NUMBER_PADDING_DP
            val sides = (NUMBER_SIDE_PADDING_DP * resources.displayMetrics.density).roundToInt()
            setPadding(sides, paddingTop, sides, paddingBottom)
            minHeight = 0
            contentDescription = description
            setOnClickListener { onClick() }
        }
        footerRow()
        val index = middle.indexOfChild(label)
        if (index >= 0) middle.removeViewAt(index)
        middle.addView(number, index.coerceAtLeast(0), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        label = number
        if (!context.inkPrefs().getBoolean(PREF_NUMBER_ICON, true)) iconWhenNoNumber = icon
        fitNumberIcon()
    }

    /** Without a page number in it the button would be empty and Settings could not be found, so the icon stays then. */
    private fun fitNumberIcon() {
        if (iconWhenNoNumber == 0) return
        (label as InkButton).icon = if (label.text.isEmpty()) iconWhenNoNumber else 0
    }

    /** Takes the page row out of the list, for a screen that puts it elsewhere, such as under its tabs. */
    fun detachFooter(): View = footerRow().also { removeView(it) }

    private fun footerRow(): LinearLayout = footer ?: FooterRow(context) { label }.apply {
        addView(middle, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
    }.also {
        footer = it
        addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** With [keepsTurn] a row taller than its page stays turned as far as it was when it is the one shown again. */
    fun setAdapter(adapter: Adapter, position: Int = 0, keepsTurn: Boolean = false) {
        this.adapter = adapter
        pendingPosition = position
        scrollList?.let { list ->
            list.adapter = ScrollAdapter(adapter)
            list.setSelection(position)
            onPageShown?.invoke(position)
            return
        }
        heights.clear()
        val isSameRow = keepsTurn && position in 0 until adapter.count && adapter.itemId(position) == overflowingId
        val turned = if (isSameRow) placeInRow else 0
        if (repaginate()) showPageOf(pendingPosition, turned)
    }

    /** Like [setAdapter], but keeps how far the row at [position] is turned or, in a scrolling list, scrolled past the top. */
    fun replaceAdapter(adapter: Adapter, position: Int) {
        val list = scrollList
        val top = list?.getChildAt(0)?.top
        setAdapter(adapter, position, keepsTurn = true)
        if (list != null && top != null) list.setSelectionFromTop(position, top)
    }

    /** The positions shown on page [index], or null for a scrolling list or a page past the end. */
    fun positionsOf(index: Int): IntRange? {
        if (scrollList != null || index < 0) return null
        val current = breaker ?: return null
        current.end(index)
        if (index >= current.knownPages) return null
        return current.start(index) until current.end(index)
    }

    fun showPageOf(position: Int) {
        scrollList?.let { return it.setSelection(position) }
        showPageOf(position, turned = 0)
    }

    private fun showPageOf(position: Int, turned: Int) {
        val current = breaker ?: return
        showPage(current.pageOf(position), turned)
    }

    fun showPageStartingAt(position: Int) {
        scrollList?.let { return it.setSelection(position) }
        if (repaginate(forcedStart = position)) showPageOf(position)
    }

    /** Turns [step] pages forward, or back when negative, as the page buttons do. */
    fun turnPage(step: Int) = flip(page + step)

    private fun flip(index: Int) {
        val current = breaker ?: return
        val isUp = (index > page) == anchorEnd
        if (turnWithinRow(isUp)) return A9Panel.onPageFlipped(context)
        current.end(index.coerceAtLeast(0))
        if (index !in 0 until current.knownPages) return
        val before = page
        showPage(index, turned = if (isUp) Int.MAX_VALUE else 0)
        if (page != before) A9Panel.onPageFlipped(context)
    }

    private fun turnWithinRow(isUp: Boolean): Boolean {
        val step = (pageView.height - (ROW_OVERLAP_DP * resources.displayMetrics.density).roundToInt()).coerceAtLeast(1)
        val turned = (turnedPx + if (isUp) -step else step).coerceIn(0, overflowPx)
        if (turned == turnedPx) return false
        turnedPx = turned
        pageView.getChildAt(0).translationY = -turned.toFloat()
        updateFooter()
        return true
    }

    /** A row taller than the page is shown from its top and turned in parts. */
    fun showPage(index: Int) = showPage(index, turned = 0)

    private fun showPage(index: Int, turned: Int) {
        val adapter = adapter ?: return
        val current = breaker ?: return
        current.end(index.coerceAtLeast(0))
        page = index.coerceIn(0, current.knownPages - 1)
        val start = current.start(page)
        // After a resize the page is rebuilt around this item; for a chat it is the newest one shown, so the bottom stays put.
        pendingPosition = if (anchorEnd) (current.end(page) - 1).coerceAtLeast(start) else start
        pageView.removeAllViews()
        val positions = start until current.end(page)
        overflowPx = if (rowsFillPages || positions.count() != 1) 0 else (rowHeight(adapter, start, pageView.width) - pageView.height).coerceAtLeast(0)
        turnedPx = turned.coerceAtMost(overflowPx)
        overflowingId = if (overflowPx > 0) adapter.itemId(start) else null
        pageView.gravity = if (alignEnd && overflowPx == 0) Gravity.BOTTOM else Gravity.TOP
        val stretching = positions.filter(adapter::stretches).toSet()
        val spread = adapter.spreads && !anchorEnd && !rowsFillPages && (current.end(page) < adapter.count && !current.endsEarly(page) || stretching.isNotEmpty() && page == 0)
        val leavesRoom = adapter.spreads && !spread && !anchorEnd && !rowsFillPages && stretching.isEmpty()
        val heightsShown = if (leavesRoom) positions.map { rowHeight(adapter, it, pageView.width) } else emptyList()
        val extra = extraOnAFullPage(heightsShown)
        for ((index, position) in positions.withIndex()) {
            val row = adapter.createView(position)
            when {
                overflowPx > 0 -> pageView.addView(row.apply { translationY = -turnedPx.toFloat() }, LayoutParams(LayoutParams.MATCH_PARENT, pageView.height + overflowPx))
                spread && (stretching.isEmpty() || position in stretching) -> pageView.addView(spreadRow(row), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 1f))
                extra > 0 -> pageView.addView(spreadRow(row).apply { minimumHeight = heightsShown[index] + extra }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                else -> pageView.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            }
        }
        updateFooter()
        onPageShown?.invoke(start)
        removeCallbacks(measureRest)
        if (!current.isComplete) postDelayed(measureRest, BACKGROUND_PAUSE_MS)
    }

    /**
     * The room each row of a page with room to spare would get on a full page of rows like them, so rows stand as far
     * apart on the last or only page as on the others and keep their height from one screen to the next. A row taller
     * than half the page gets none: a full page of such rows would be that one row stretched to the bottom, its content
     * pushed down to the middle of the screen.
     */
    private fun extraOnAFullPage(rowHeights: List<Int>): Int {
        if (rowHeights.isEmpty()) return 0
        val pageHeight = pageView.height
        val average = rowHeights.average()
        val fit = ((pageHeight + dividerPx) / (average + dividerPx)).toInt().coerceAtLeast(rowHeights.size)
        if (fit < 2) return 0
        return ((pageHeight - (fit - 1) * dividerPx) / fit.toDouble() - average).toInt().coerceAtLeast(0)
    }

    /**
     * A page followed by another shares out the room its next row did not fit in, so no blank band is left under the
     * last row: each row is centred in an equal share, which keeps the dividers halfway between rows. Rows of a uniform
     * height are sized by their adapter to fill the page already.
     */
    private fun spreadRow(row: View) = FrameLayout(context).apply {
        addView(row, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
    }

    private fun updateFooter() {
        val current = breaker ?: return
        val count = adapter?.count ?: 0
        val hasFirst = page > 0
        val hasLast = page < current.knownPages - 1
        prev.visibility = pagerVisibility(turnedPx > 0 || if (anchorEnd) hasLast else hasFirst)
        next.visibility = pagerVisibility(turnedPx < overflowPx || if (anchorEnd) hasFirst else hasLast)
        startSlot.invalidate()
        endSlot.invalidate()
        label.text = when {
            count == 0 -> ""
            anchorEnd && !current.isComplete -> ""
            anchorEnd -> context.getString(R.string.page_of, current.knownPages - page, current.knownPages)
            current.isComplete -> context.getString(R.string.page_of, page + 1, current.knownPages)
            else -> context.getString(R.string.page_of_unknown, page + 1)
        }
        fitNumberIcon()
    }

    private fun pagerVisibility(shown: Boolean) = when {
        isPagerHidden -> GONE
        shown -> VISIBLE
        else -> INVISIBLE
    }

    private fun repaginate(forcedStart: Int? = null): Boolean {
        val adapter = adapter ?: return false
        val width = pageView.width
        val height = pageView.height
        if (width == 0 || height == 0) return false
        if (width != heightsWidth) {
            heights.clear()
            heightsWidth = width
        }
        val uniform = adapter.uniformHeight(width, height)
        rowsFillPages = uniform != null
        val heightOf = { position: Int -> uniform ?: rowHeight(adapter, position, width) }
        breaker = (if (anchorEnd) EndAnchoredPageBreaker(adapter.count, height, dividerPx, heightOf)
        else PageBreaker(adapter.count, height, dividerPx, forcedStart, heightOf)).apply { if (uniform != null) measure(adapter.count) }
        return true
    }

    private fun rowHeight(adapter: Adapter, position: Int, width: Int): Int =
        heights.getOrPut(adapter.itemId(position)) { measureHeight(adapter.createView(position), width) }

    private fun measureHeight(view: View, width: Int): Int {
        view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        return view.measuredHeight
    }

    private fun pagerButton(icon: Int, description: Int, onClick: () -> Unit) = iconButton(context, icon, context.getString(description)).apply {
        iconSizeDp = PAGE_ICON_DP
        minWidth = minHeight
        visibility = INVISIBLE
        setOnClickListener { onClick() }
    }

    private fun scrollList(context: Context) = ListView(context).apply {
        divider = if (dividers) divider(context) else null
        dividerHeight = dividerPx
        selector = ColorDrawable(Color.TRANSPARENT)
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        isStackFromBottom = alignEnd
        setOnScrollListener(object : AbsListView.OnScrollListener {
            private var lastFirst = -1

            override fun onScrollStateChanged(view: AbsListView, scrollState: Int) = Unit

            override fun onScroll(view: AbsListView, firstVisibleItem: Int, visibleItemCount: Int, totalItemCount: Int) {
                if (firstVisibleItem == lastFirst) return
                lastFirst = firstVisibleItem
                onPageShown?.invoke(firstVisibleItem)
            }
        })
    }

    private fun divider(context: Context) = InsetDrawable(DottedDrawable(context), dividerInsetPx, 0, dividerInsetPx, 0)

    private class ScrollAdapter(private val items: Adapter) : BaseAdapter() {
        override fun getCount() = items.count
        override fun getItem(position: Int): Any = position
        override fun getItemId(position: Int) = items.itemId(position)
        override fun hasStableIds() = true
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View = items.createView(position)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(measureRest)
    }

    private inner class PageView(context: Context) : LinearLayout(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop * 2
        private var downX = 0f
        private var downY = 0f
        private var swiping = false

        init {
            orientation = VERTICAL
            if (alignEnd) gravity = Gravity.BOTTOM
            if (dividers) {
                showDividers = SHOW_DIVIDER_MIDDLE
                dividerDrawable = divider(context)
            }
        }

        override fun shouldDelayChildPressedState() = true

        /** A page made for the old size is not drawn: on e-ink that frame stays visible until the panel's next refresh. */
        private var isStale = false

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val keepTop = breaker != null && oldh != 0
            isStale = keepTop
            post {
                isStale = false
                if (repaginate(forcedStart = pendingPosition.takeIf { keepTop })) showPageOf(pendingPosition, turned = if (keepTop) placeInRow else 0) else invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (!isStale) super.onDraw(canvas)
        }

        override fun dispatchDraw(canvas: Canvas) {
            if (!isStale) super.dispatchDraw(canvas)
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            track(event)
            return swiping
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            track(event)
            if (event.actionMasked == MotionEvent.ACTION_UP && swiping) flip(if (event.y < downY) page - towardsTop else page + towardsTop)
            return true
        }

        private fun track(event: MotionEvent) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    swiping = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.y - downY
                    if (abs(dy) > touchSlop && abs(dy) > abs(event.x - downX)) swiping = true
                }
            }
        }
    }

    companion object {
        const val PREF_SCROLL = "lists_scroll"
        const val PAGE_ICON_DP = 28f

        /** Off to leave the icon out from under a page number that opens something; a tap on the number still does. */
        const val PREF_NUMBER_ICON = "page_number_icon"
        const val ROW_PADDING_DP = 8f
        private const val REACH_DP = 24f
        private const val ROW_OVERLAP_DP = 24f
        private const val NUMBER_ICON_DP = 16f
        private const val NUMBER_PADDING_DP = 6f
        private const val NUMBER_SIDE_PADDING_DP = 16f
        private const val BACKGROUND_CHUNK = 3
        private const val BACKGROUND_PAUSE_MS = 16L
    }
}
