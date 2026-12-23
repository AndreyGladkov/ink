package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.graphics.Color
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.andreygladkov.ink.A9_HEIGHT
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.A9_WIDTH
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
class InkPagedListTest {
    @Test fun alikeItemsArePagedAtOnceWithoutBuildingThemAll() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, dividers = false)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
        val built = mutableListOf<Int>()
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = 10_000
            override fun itemId(position: Int) = position.toLong()
            override fun uniformHeight(widthPx: Int, pageHeightPx: Int) = 100
            override fun createView(position: Int): View = TextView(activity).apply {
                built += position
                text = "item $position"
                height = 100
            }
        })
        shadowOf(Looper.getMainLooper()).idle()
        val perPage = list.positionsOf(0)!!.count()
        assertTrue(perPage in 9..11, "a page holds $perPage")
        assertEquals((10_000 + perPage - 1) / perPage, list.pageCount)
        assertEquals(perPage until 2 * perPage, list.positionsOf(1))
        assertEquals(null, list.positionsOf(list.pageCount))
        assertTrue(built.distinct().size <= perPage, "built ${built.distinct().size} items")
    }

    @Test fun aShorterListKeepsTheTopRowOfItsPageInPlace() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, dividers = false)
        val frame = FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) }
        activity.setContentView(frame)
        list.setAdapter(rows(activity))
        shadowOf(Looper.getMainLooper()).idle()
        list.showPage(2)
        val top = list.firstPosition
        list.layoutParams = list.layoutParams.apply { height = 1050 }
        frame.requestLayout()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(top, list.firstPosition)
        assertEquals("item $top", shown(list).first())
    }

    @Test fun aPageFollowedByAnotherSharesOutTheRoomLeftUnderItsLastRow() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, dividers = false)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1050)) })
        list.setAdapter(rows(activity))
        shadowOf(Looper.getMainLooper()).idle()
        val rows = list.find<TextView>().filter { it.text.startsWith("item") }
        val page = rows.first().parent.parent as View
        val shares = rows.map { (it.parent as View).height }
        assertTrue(shares.all { it > 100 && abs(it - shares.first()) <= 1 }, "$shares")
        assertTrue(page.height - shares.sum() < rows.size, "${page.height} vs ${shares.sum()}")
        assertTrue(rows.all { abs((it.top + it.bottom) - (it.parent as View).height) <= 1 })
    }

    @Test fun theLastPageAndAOnePageListKeepTheRowHeightOfAFullPageAndLeaveTheRestUnderThem() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, dividers = false)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1050)) })
        fun shares() = list.find<TextView>().filter { it.text.startsWith("item") }.map { it.parent as View }
        list.setAdapter(rows(activity, count = 35))
        shadowOf(Looper.getMainLooper()).idle()
        val full = shares().first().height
        val perPage = list.positionsOf(0)!!.count()
        list.showPage(list.pageCount - 1)
        shadowOf(Looper.getMainLooper()).idle()
        val last = shares()
        assertTrue(last.size < perPage, "${last.size} of $perPage")
        assertTrue(last.all { it.height == full }, "${last.map { it.height }} vs $full")
        assertEquals(0, last.first().top)

        list.setAdapter(rows(activity, count = 3))
        shadowOf(Looper.getMainLooper()).idle()
        val alone = shares()
        assertTrue(alone.all { it.height == full }, "${alone.map { it.height }} vs $full")
        assertTrue(alone.last().bottom < (alone.last().parent as View).height - 500)
    }

    @Test fun aRowTallerThanHalfThePageStaysAtTheTopAndARowThatGrewIsNotCut() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, dividers = false)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1050)) })
        var rowHeight = 500
        fun rowsOf(count: Int) = object : InkPagedList.Adapter {
            override val count = count
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View = TextView(activity).apply { text = "item $position"; height = rowHeight }
        }
        list.setAdapter(rowsOf(1))
        shadowOf(Looper.getMainLooper()).idle()
        val tall = list.find<TextView>().single { it.text == "item 0" }
        assertEquals(0, IntArray(2).also(tall::getLocationInWindow)[1] - IntArray(2).also(list::getLocationInWindow)[1])

        rowHeight = 100
        list.setAdapter(rowsOf(3))
        shadowOf(Looper.getMainLooper()).idle()
        rowHeight = 150
        list.showPage(0)
        shadowOf(Looper.getMainLooper()).idle()
        val grown = list.find<TextView>().filter { it.text.startsWith("item") }
        assertTrue(grown.all { it.height == 150 }, "${grown.map { it.height }}")
    }

    @Test fun aPageMadeForMoreRoomIsNotDrawnUntilItIsRebuiltWithWholeRows() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, dividers = false)
        val frame = FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1050)) }
        activity.setContentView(frame)
        list.setAdapter(rows(activity))
        shadowOf(Looper.getMainLooper()).idle()
        list.layoutParams = list.layoutParams.apply { height = 600 }
        val page = list.find<TextView>().first { it.text.startsWith("item") }.parent.parent as View
        val stale = render(frame)
        val pageBottom = IntArray(2).also(page::getLocationInWindow)[1] + page.height
        assertTrue((0 until pageBottom).all { y -> (0 until A9_WIDTH).all { x -> stale.getPixel(x, y) == stale.getPixel(0, 0) } }, "the old page was drawn")
        shadowOf(Looper.getMainLooper()).idle()
        render(frame)
        val rows = list.find<TextView>().filter { it.text.startsWith("item") }
        assertTrue(rows.all { (it.parent as View).height >= 100 }, "${rows.map { (it.parent as View).height }}")
    }

    @Test fun stretchingItemsTakeTheRoomOfAOnePageListAndTheLastOfSeveralPagesKeepsItsHeights() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, dividers = false)
        val frame = FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1000)) }
        activity.setContentView(frame)
        fun stretching(count: Int) = object : InkPagedList.Adapter {
            override val count = count
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View = TextView(activity).apply { text = "item $position"; height = 150 }
            override fun stretches(position: Int) = position > 0
        }
        list.setAdapter(stretching(3))
        shadowOf(Looper.getMainLooper()).idle()
        val rows = list.find<TextView>().filter { it.text.startsWith("item") }
        assertEquals(150, rows.first().height)
        assertTrue(rows.drop(1).all { (it.parent as View).height > 300 }, rows.map { (it.parent as View).height }.toString())

        list.setAdapter(stretching(12))
        shadowOf(Looper.getMainLooper()).idle()
        list.showPage(list.pageCount - 1)
        shadowOf(Looper.getMainLooper()).idle()
        val last = list.find<TextView>().filter { it.text.startsWith("item") }
        assertTrue(last.all { it.height == 150 && it.parent === last.first().parent })
    }

    @Test fun aChatAsksPastItsOldestPageGetsNothing() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, anchorEnd = true, dividers = false)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = 40
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View = TextView(activity).apply { height = 100 }
        }, position = 39)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(null, list.positionsOf(list.pageCount))
        list.showPage(list.pageCount + 1)
        assertEquals(list.pageCount - 1, list.page)
    }

    @Test fun chatStaysOnTheNewestItemsWhenItGetsShorter() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, anchorEnd = true, dividers = false)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = 40
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View = TextView(activity).apply {
                text = "item $position"
                height = 100
            }
        }, position = 39)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("item 39", shown(list).last())
        list.layoutParams = list.layoutParams.apply { height = 700 }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("item 39", shown(list).last())
        assertEquals(0, list.page)
    }

    @Test fun aFooterViewTakesAnEndSlotOrARowOfItsOwnWhenScrolling() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val paged = InkPagedList(activity)
        val home = InkButton(activity).apply { icon = R.drawable.ic_page_down }
        paged.addFooterView(home)
        val slot = home.parent as LinearLayout
        val row = slot.parent as LinearLayout
        assertEquals(slot, row.getChildAt(row.childCount - 1))
        val next = row.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_next) }
        render(paged, A9_WIDTH, A9_HEIGHT)
        assertEquals(next.minHeight, row.height)
        assertEquals(row.height, home.height)
        val nextLeft = next.left
        home.visibility = View.GONE
        render(paged, A9_WIDTH, A9_HEIGHT)
        assertEquals(nextLeft, next.left)

        activity.inkPrefs().edit().putBoolean(InkPagedList.PREF_SCROLL, true).commit()
        val scrolling = InkPagedList(activity)
        val back = InkButton(activity).apply { icon = R.drawable.ic_page_down }
        scrolling.addFooterView(back, atStart = true)
        val own = back.parent as LinearLayout
        assertEquals(back, own.getChildAt(0))
        assertEquals(2, own.childCount)
        render(scrolling, A9_WIDTH, A9_HEIGHT)
        assertEquals(back.minHeight, own.height)
    }

    @Test fun aHiddenPagerLeavesItsRoomToTheEndsAndComesBackOnItsPage() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
        list.setAdapter(rows(activity))
        shadowOf(Looper.getMainLooper()).idle()
        list.showPage(1)
        fun button(description: Int) = list.find<InkButton>().single { it.contentDescription == activity.getString(description) }
        val label = list.find<InkTextView>().single { it.text.toString().contains("/") }

        list.isPagerHidden = true
        assertEquals(listOf(View.GONE, View.GONE, View.INVISIBLE), listOf(button(R.string.page_prev).visibility, button(R.string.page_next).visibility, label.visibility))
        list.showPage(2)
        assertEquals(View.GONE, button(R.string.page_prev).visibility)

        list.isPagerHidden = false
        assertEquals(listOf(View.VISIBLE, View.VISIBLE, View.VISIBLE), listOf(button(R.string.page_prev).visibility, button(R.string.page_next).visibility, label.visibility))
        assertEquals("3 / ${list.pageCount}", label.text.toString())
    }

    @Test fun aScrollingListStillGivesAPageRowToPlaceElsewhere() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.inkPrefs().edit().putBoolean(InkPagedList.PREF_SCROLL, true).commit()
        val list = InkPagedList(activity)
        val row = list.detachFooter()
        assertEquals(null, row.parent)
        assertTrue(list.find<View>().none { it === row })
    }

    @Test fun thePageButtonsKeepTheirPlaceBesideTheEndsWhateverTheEndsHold() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        fun shownList(withStart: Boolean): InkPagedList {
            val list = InkPagedList(activity)
            if (withStart) list.addFooterView(iconButton(activity, R.drawable.ic_settings, "start"), atStart = true)
            activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
            list.setAdapter(object : InkPagedList.Adapter {
                override val count = 40
                override fun itemId(position: Int) = position.toLong()
                override fun createView(position: Int): View = TextView(activity).apply { height = 100 }
            })
            shadowOf(Looper.getMainLooper()).idle()
            list.showPage(1)
            render(list, A9_WIDTH, 1200)
            return list
        }
        fun button(list: InkPagedList, description: Int) = list.find<InkButton>().single { it.contentDescription == activity.getString(description) }
        val bare = shownList(withStart = false)
        val full = shownList(withStart = true)
        assertEquals(button(bare, R.string.page_prev).left, button(full, R.string.page_prev).left)
        assertEquals(button(bare, R.string.page_next).left, button(full, R.string.page_next).left)
        val prev = button(full, R.string.page_prev)
        val next = button(full, R.string.page_next)
        val buttonWidth = (InkButton.MIN_HEIGHT_DP * activity.resources.displayMetrics.density).roundToInt()
        assertTrue(prev.left >= buttonWidth && A9_WIDTH - next.right >= buttonWidth, "${prev.left}, ${next.right}")
        assertEquals(listOf(prev.minHeight, next.minHeight), listOf(prev.height, next.height))
        val iconOnly = iconButton(activity, R.drawable.ic_settings, "")
        assertEquals(listOf(iconOnly.minWidth, iconOnly.minWidth), listOf(prev.minWidth, next.minWidth))
        assertTrue(prev.iconSizeDp > iconOnly.iconSizeDp && next.iconSizeDp > iconOnly.iconSizeDp)
        val label = full.find<InkTextView>().single { it.text.toString().contains("/") }
        val middle = label.parent as View
        val center = middle.left + label.left + label.width / 2
        assertTrue(abs(center - A9_WIDTH / 2) <= 1, "number centred at $center")
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aSlotIsSetApartByALineOnlyBesideAShownPageButton() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity)
        val start = iconButton(activity, R.drawable.ic_settings, "start")
        val end = iconButton(activity, R.drawable.ic_settings, "end")
        list.addFooterView(start, atStart = true)
        list.addFooterView(end)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = 40
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View = TextView(activity).apply { height = 100 }
        })
        shadowOf(Looper.getMainLooper()).idle()
        val picture = render(list, A9_WIDTH, 1200)
        val row = start.parent.parent as View
        fun lineAt(x: Int) = (row.top until row.bottom).any { picture.getPixel(x, it) == Color.BLACK }
        val startSlot = start.parent as View
        val endSlot = end.parent as View
        assertFalse(lineAt(startSlot.right - 1), "a line beside the hidden page up")
        assertTrue(lineAt(endSlot.left), "no line beside page down")
    }

    @Test fun thePageNumberCanOpenItsActionWithoutAnIconUnderIt() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.inkPrefs().edit().putBoolean(InkPagedList.PREF_NUMBER_ICON, false).commit()
        val list = InkPagedList(activity)
        var opened = 0
        list.setPageNumberAction(R.drawable.ic_settings, "Настройки") { opened++ }
        val number = list.find<InkButton>().single { it.contentDescription == "Настройки" }
        assertEquals(R.drawable.ic_settings, number.icon, "an empty list has no number, so the icon is all there is to tap")
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
        list.setAdapter(rows(activity))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(number.text.isNotEmpty())
        assertEquals(0, number.icon)
        number.performClick()
        assertEquals(1, opened)
    }

    @Test fun aTapBesideAPageRowButtonPressesItAndItsOutlineKeepsItsSize() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.inkPrefs().edit().putBoolean(InkPagedList.PREF_NUMBER_ICON, false).commit()
        val list = InkPagedList(activity)
        var opened = 0
        list.setPageNumberAction(R.drawable.ic_settings, "Настройки") { opened++ }
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = 40
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View = TextView(activity).apply { height = 100 }
        })
        shadowOf(Looper.getMainLooper()).idle()
        render(list, A9_WIDTH, 1200)
        val number = list.find<InkButton>().single { it.contentDescription == "Настройки" }
        val next = list.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_next) }
        val row = number.parent.parent as ViewGroup
        val numberSize = number.width to number.height
        fun at(view: View): IntArray = IntArray(2).also(view::getLocationInWindow)
        fun tapRow(x: Int, y: Int) {
            val rowAt = at(row)
            listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
                row.dispatchTouchEvent(MotionEvent.obtain(0, 0, action, (x - rowAt[0]).toFloat(), (y - rowAt[1]).toFloat(), 0))
            }
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertTrue(number.height < row.height, "the number alone is shorter than its row")
        tapRow(at(number)[0] + number.width / 2, at(row)[1] + row.height - 1)
        assertEquals(1, opened)
        tapRow(at(next)[0] + next.width + 2, at(next)[1] + next.height / 2)
        assertEquals(1, list.page)
        tapRow((at(number)[0] + number.width + at(next)[0]) / 2, at(row)[1] + 1)
        assertEquals(1 to 1, opened to list.page)
        assertEquals(numberSize, number.width to number.height)
    }

    @Test fun aTapOnAPageArrowHiddenOnTheFirstPageDoesNotPressTheButtonBesideIt() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity)
        var added = 0
        list.addFooterView(InkButton(activity).apply { text = "+"; setOnClickListener { added++ } }, atStart = true)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = 40
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View = TextView(activity).apply { height = 100 }
        })
        shadowOf(Looper.getMainLooper()).idle()
        render(list, A9_WIDTH, 1200)
        val previous = list.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_prev) }
        assertEquals(View.INVISIBLE, previous.visibility)
        val row = generateSequence(previous.parent as View) { it.parent as? View }.first { it.javaClass.simpleName == "FooterRow" }
        val rowAt = IntArray(2).also(row::getLocationInWindow)
        val at = IntArray(2).also(previous::getLocationInWindow)
        val x = (at[0] - rowAt[0] + 2).toFloat()
        val y = (at[1] - rowAt[1] + previous.height / 2).toFloat()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { row.dispatchTouchEvent(MotionEvent.obtain(0, 0, it, x, y, 0)) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, added)
    }

    @Test fun aScrollingListKeepsTheSettingsIconEvenWhenItIsTurnedOff() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.inkPrefs().edit().putBoolean(InkPagedList.PREF_NUMBER_ICON, false).putBoolean(InkPagedList.PREF_SCROLL, true).commit()
        val list = InkPagedList(activity)
        list.setPageNumberAction(R.drawable.ic_settings, "Настройки") {}
        render(list, A9_WIDTH, 1200)
        val settings = list.find<InkButton>().single { it.contentDescription == "Настройки" }
        assertEquals(R.drawable.ic_settings, settings.icon)
        assertTrue(settings.width > 0)
    }

    @Test fun thePageNumberActionStaysInAScrollingList() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.inkPrefs().edit().putBoolean(InkPagedList.PREF_SCROLL, true).commit()
        val list = InkPagedList(activity)
        var opened = 0
        list.addFooterView(iconButton(activity, R.drawable.ic_page_down, "end"))
        list.setPageNumberAction(R.drawable.ic_settings, "Настройки") { opened++ }
        render(list, A9_WIDTH, 1200)
        val settings = list.find<InkButton>().single { it.contentDescription == "Настройки" }
        assertTrue(settings.visibility == View.VISIBLE && settings.width > 0)
        assertTrue(settings.isFillRounded)
        settings.performClick()
        assertEquals(1, opened)
    }

    @Test fun aScrollingListKeepsItsOffsetWhenItsRowsAreReplaced() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.inkPrefs().edit().putBoolean(InkPagedList.PREF_SCROLL, true).commit()
        val list = InkPagedList(activity, dividers = false)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 1200)) })
        list.setAdapter(rows(activity))
        shadowOf(Looper.getMainLooper()).idle()
        val scrolling = list.find<android.widget.ListView>().single()
        scrolling.setSelectionFromTop(5, -40)
        shadowOf(Looper.getMainLooper()).idle()
        list.replaceAdapter(rows(activity), list.firstPosition)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(5, scrolling.firstVisiblePosition)
        assertEquals(-40, scrolling.getChildAt(0).top)
    }

    private fun rows(activity: Activity, count: Int = 40) = object : InkPagedList.Adapter {
        override val count = count
        override fun itemId(position: Int) = position.toLong()
        override fun createView(position: Int): View = TextView(activity).apply {
            text = "item $position"
            height = 100
        }
    }

    private fun shown(list: InkPagedList) = list.find<TextView>().filter { it.text.startsWith("item") }.map { it.text.toString() }

    @Test fun aRowTallerThanThePageIsTurnedInPartsBeforeTheNextRow() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, anchorEnd = true, dividers = false, alignEnd = false)
        activity.setContentView(FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 600)) })
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = 2
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View = TextView(activity).apply {
                text = "item $position"
                height = if (position == 1) 800 else 100
            }
        }, position = 1)
        shadowOf(Looper.getMainLooper()).idle()
        fun row() = list.find<TextView>().single { it.text.startsWith("item") }
        fun turn(description: String) = list.find<InkButton>().single { it.contentDescription == description }.performClick()
        assertEquals("item 1", row().text.toString())
        assertEquals(800, row().height)
        assertEquals(0, row().translationY.roundToInt())
        turn("Следующая страница")
        val hidden = 800 - (row().parent as View).height
        assertEquals(-hidden.toFloat(), row().translationY)
        turn("Предыдущая страница")
        assertEquals(0, row().translationY.roundToInt())
        turn("Предыдущая страница")
        assertEquals("item 0", row().text.toString())
        turn("Следующая страница")
        assertEquals("item 1", row().text.toString())
        assertEquals(0, row().translationY.roundToInt())
    }

    private fun chatWithATallRow(activity: Activity, list: InkPagedList, listHeight: Int): FrameLayout {
        val frame = FrameLayout(activity).apply { addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, listHeight)) }
        activity.setContentView(frame)
        list.setAdapter(tallLast(activity), position = 1)
        shadowOf(Looper.getMainLooper()).idle()
        return frame
    }

    private fun tallLast(activity: Activity) = object : InkPagedList.Adapter {
        override val count = 2
        override fun itemId(position: Int) = position.toLong()
        override fun createView(position: Int): View = TextView(activity).apply {
            text = "item $position"
            height = if (position == 1) 1500 else 100
        }
    }

    private fun InkPagedList.shownRow() = find<TextView>().single { it.text.startsWith("item") }

    private fun InkPagedList.resize(to: Int) {
        layoutParams = layoutParams.apply { height = to }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun InkPagedList.press(description: String) = find<InkButton>().single { it.contentDescription == description }.performClick()

    @Test fun aRowTallerThanThePageStaysWhereItIsReadWhenTheListChangesHeight() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, anchorEnd = true, dividers = false)
        chatWithATallRow(activity, list, 600)
        list.resize(500)
        assertEquals(0, list.shownRow().translationY.roundToInt())
        list.press("Следующая страница")
        val turned = list.shownRow().translationY
        assertTrue(turned < 0)
        list.resize(450)
        assertEquals(turned, list.shownRow().translationY)
        repeat(5) { list.press("Следующая страница") }
        list.resize(400)
        assertEquals(-(1500f - (list.shownRow().parent as View).height), list.shownRow().translationY)
    }

    @Test fun aTurnedRowStaysTurnedWhenTheListIsLoadedAgainButNotWhenAnotherRowIsShown() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = InkPagedList(activity, anchorEnd = true, dividers = false)
        chatWithATallRow(activity, list, 600)
        list.press("Следующая страница")
        val turned = list.shownRow().translationY
        list.setAdapter(tallLast(activity), position = 1, keepsTurn = true)
        assertEquals(turned, list.shownRow().translationY)
        list.setAdapter(tallLast(activity), position = 0, keepsTurn = true)
        assertEquals("item 0", list.shownRow().text.toString())
        list.setAdapter(tallLast(activity), position = 1, keepsTurn = true)
        assertEquals(0, list.shownRow().translationY.roundToInt())
    }
}
