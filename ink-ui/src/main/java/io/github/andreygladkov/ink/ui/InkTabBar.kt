package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import kotlin.math.roundToInt

interface InkTab {
    @get:StringRes val title: Int
    @get:DrawableRes val icon: Int

    /** What the tab is called; a tab named by the user has no resource of its own for it. */
    fun label(context: Context): String = context.getString(title)

    /** Stands for the tab where others show only an icon, for one with no [icon]. */
    fun shortLabel(context: Context): String = ""
}

/**
 * A [floating] bar is a rounded block of words, or without [showLabels] of icons, the chosen one also named while
 * [namesChosen], sized to them and meant to sit centred above the page row; otherwise the tabs share the screen's
 * width under a line. A floating bar of more than [maxShown] tabs shows that many around the chosen one.
 */
class InkTabBar<T : InkTab>(
    context: Context,
    private val tabs: List<T>,
    private val showLabels: Boolean,
    private val onSelect: (T) -> Unit,
    private val floating: Boolean = false,
    private val namesChosen: Boolean = context.inkPrefs().getBoolean(PREF_CHOSEN_NAME, CHOSEN_NAME_BY_DEFAULT),
    private val maxShown: Int = Int.MAX_VALUE,
) : LinearLayout(context) {
    private val inkStyle = InkStyle.of(context)
    private val line = Paint().apply {
        isAntiAlias = false
        color = inkStyle.foreground
    }
    private val linePx = (InkStyle.LINE_DP * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
    private val outline = FloatingOutline(context)
    private val buttons = tabs.associateWith { tab -> if (floating) word(tab) else cell(tab) }

    private val counts = HashMap<T, Int>()
    private var fittedForWidth = -1
    private var firstShown = 0
    private val shownButtons get() = buttons.values.filter { it.visibility != GONE }

    var selected: T? = null
        private set

    init {
        orientation = HORIZONTAL
        setWillNotDraw(false)
        if (floating) {
            val inset = (FloatingOutline.INSET_DP * resources.displayMetrics.density).roundToInt()
            setPadding(inset, inset, inset, inset)
            buttons.values.forEach { addView(it, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)) }
        } else {
            setPadding(0, linePx, 0, 0)
            buttons.values.forEach { addView(it, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)) }
        }
    }

    private fun cell(tab: T) = InkButton(context).apply {
        paddingDp = TAB_PADDING_DP
        icon = tab.icon
        iconSizeDp = TAB_ICON_DP
        if (showLabels) {
            text = tab.label(context)
            maxLines = 1
            val padding = (LABEL_PADDING_DP * resources.displayMetrics.density).roundToInt()
            setPadding(padding, paddingTop, padding, paddingBottom)
        } else {
            contentDescription = tab.label(context)
        }
        isBordered = false
        setOnClickListener { select(tab, afterRedraw = true) }
    }

    private fun word(tab: T) = FloatingOutline.item(context).apply {
        if (showLabels) {
            text = tab.label(context)
        } else {
            icon = tab.icon
            text = tab.shortLabel(context)
            contentDescription = tab.label(context)
        }
        setOnClickListener { select(tab, afterRedraw = true) }
    }

    /** Keeps the selected tab for the screen built again after this one; [savedSelection] reads it back. */
    fun saveSelection(outState: Bundle) {
        selected?.let { outState.putInt(STATE_SELECTED, tabs.indexOf(it)) }
    }

    fun savedSelection(savedInstanceState: Bundle?): T? = savedInstanceState?.getInt(STATE_SELECTED, -1)?.let(tabs::getOrNull)

    fun setBadge(tab: T, count: Int) {
        counts[tab] = count
        showCount(tab)
    }

    /** A named tab carries its count in the name, where a badge would cover the first letters. */
    private fun showCount(tab: T) {
        val button = buttons.getValue(tab)
        val count = counts[tab] ?: 0
        val isNamed = floating && (showLabels || namesChosen && tab == selected)
        button.badge = if (count > 0 && !isNamed && tab.icon != 0) count.toString() else null
        if (!floating) return
        val title = if (isNamed) tab.label(context) else tab.shortLabel(context)
        val text = when {
            title.isEmpty() -> ""
            count > 0 -> "$title $count"
            else -> title
        }
        if (button.text.toString() == text) return
        button.text = text
        fittedForWidth = -1
    }

    internal var onSelectionChanged: (() -> Unit)? = null

    /** Selects the tab [by] places from the chosen one; false when there is none there. */
    fun step(by: Int): Boolean {
        val tab = tabs.getOrNull(tabs.indexOf(selected) + by) ?: return false
        select(tab, afterRedraw = true)
        return true
    }

    fun select(tab: T, afterRedraw: Boolean = false) {
        if (tab == selected) return
        selected = tab
        onSelectionChanged?.invoke()
        buttons.forEach { (t, button) -> button.isSelected = t == tab }
        if (floating) tabs.forEach(::showCount)
        showAround(tabs.indexOf(tab))
        // The animation callback runs before this frame's traversal and the post after it, so the new
        // selection reaches the panel before the tab's content is built.
        if (afterRedraw) postOnAnimation { post { if (selected == tab) onSelect(tab) } } else onSelect(tab)
    }

    /** The chosen tab keeps a neighbour on either side while there is one, so the way on is always in sight. */
    private fun showAround(index: Int) {
        if (tabs.size <= maxShown) return
        firstShown = firstShown.coerceIn(index - maxShown + 2, (index - 1).coerceAtLeast(index - maxShown + 2)).coerceIn(0, tabs.size - maxShown)
        tabs.forEachIndexed { at, tab -> buttons.getValue(tab).visibility = if (at in firstShown until firstShown + maxShown) VISIBLE else GONE }
        fittedForWidth = -1
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        when {
            showLabels && floating -> fitWords(MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight)
            showLabels -> fitLabels(MeasureSpec.getSize(widthMeasureSpec) / buttons.size)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun fitLabels(tabWidthPx: Int) {
        if (tabWidthPx <= 0 || tabWidthPx == fittedForWidth) return
        fittedForWidth = tabWidthPx
        val scale = fittedLabelScale(buttons.values, tabWidthPx, InkStyle.SECONDARY_SCALE)
        buttons.values.forEach { it.textScale = scale }
    }

    private fun fitWords(rowWidthPx: Int) {
        if (rowWidthPx <= 0 || rowWidthPx == fittedForWidth) return
        fittedForWidth = rowWidthPx
        val scale = scaleOfWords(rowWidthPx, FLOATING_WORD_PADDING_DP).takeIf { it >= InkStyle.SECONDARY_SCALE }
            ?: scaleOfWords(rowWidthPx, TIGHT_WORD_PADDING_DP)
        buttons.values.forEach { it.textScale = scale }
    }

    private fun scaleOfWords(rowWidthPx: Int, paddingDp: Float): Float {
        val side = (paddingDp * resources.displayMetrics.density).roundToInt()
        buttons.values.forEach { it.setPadding(side, 0, side, 0) }
        return fittedRowScale(shownButtons, rowWidthPx, InkStyle.SECONDARY_SCALE)
    }

    override fun onDraw(canvas: Canvas) {
        if (floating) outline.draw(canvas, this) else canvas.drawRect(0f, 0f, width.toFloat(), linePx.toFloat(), line)
    }

    companion object {
        const val PREF_LABELS = "tab_labels"
        const val LABELS_BY_DEFAULT = false
        const val PREF_CHOSEN_NAME = "tab_chosen_name"
        const val CHOSEN_NAME_BY_DEFAULT = true

        private const val STATE_SELECTED = "tab_bar_selected"
        private const val LABEL_PADDING_DP = 4f
        private const val TAB_PADDING_DP = 8f
        private const val TAB_ICON_DP = 24f
        private const val FLOATING_WORD_PADDING_DP = 14f
        private const val TIGHT_WORD_PADDING_DP = 6f
    }
}
