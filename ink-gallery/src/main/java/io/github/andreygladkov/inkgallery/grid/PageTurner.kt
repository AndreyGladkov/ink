package io.github.andreygladkov.inkgallery.grid

import android.app.Activity
import android.view.Gravity
import android.widget.LinearLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.R as InkR

/** The page number of [list] between its arrows, for a bar shown while the list's own page row is covered. */
class PageTurner(activity: Activity, private val list: InkPagedList) : LinearLayout(activity) {
    private val previous = arrow(activity, InkR.drawable.ic_page_up, InkR.string.page_prev, -1)
    private val next = arrow(activity, InkR.drawable.ic_page_down, InkR.string.page_next, 1)
    private val number = InkTextView(activity).apply { textScale = InkStyle.SECONDARY_SCALE }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(previous)
        addView(number)
        addView(next)
    }

    fun update() {
        isVisible = list.positionsOf(1) != null
        if (!isVisible) return
        number.text = context.getString(InkR.string.page_of, list.page + 1, list.pageCount)
        previous.isInvisible = list.page == 0
        next.isInvisible = list.page == list.pageCount - 1
    }

    private fun arrow(activity: Activity, icon: Int, description: Int, step: Int) =
        InkHeader.fit(InkHeader.button(activity, icon, activity.getString(description)) { list.turnPage(step) })
}
