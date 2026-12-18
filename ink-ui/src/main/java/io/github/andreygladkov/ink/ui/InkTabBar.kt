package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import kotlin.math.roundToInt

interface InkTab {
    @get:StringRes val title: Int
    @get:DrawableRes val icon: Int
}

/**
 * A [floating] bar is a rounded block of words, or without [showLabels] of icons, the chosen one also named while
 * [namesChosen], sized to them and meant to sit centred above the page row; otherwise the tabs share the screen's
 * width under a line.
 */
class InkTabBar<T : InkTab>(
    context: Context,
    private val tabs: List<T>,
    private val showLabels: Boolean,
    private val onSelect: (T) -> Unit,
    private val floating: Boolean = false,
    private val namesChosen: Boolean = context.inkPrefs().getBoolean(PREF_CHOSEN_NAME, CHOSEN_NAME_BY_DEFAULT),
) : LinearLayout(context) {
    private val inkStyle = InkStyle.of(context)
    private val line = Paint().apply {
        isAntiAlias = false
        color = inkStyle.foreground
    }
    private val linePx = (InkStyle.LINE_DP * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
    private val outline = RectF()
    private val buttons = tabs.associateWith { tab -> if (floating) word(tab) else cell(tab) }

    private var fittedForWidth = -1

    var selected: T? = null
        private set

    init {
        orientation = HORIZONTAL
        setWillNotDraw(false)
        if (floating) {
            val inset = (FLOATING_INSET_DP * resources.displayMetrics.density).roundToInt()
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
            setText(tab.title)
            maxLines = 1
            val padding = (LABEL_PADDING_DP * resources.displayMetrics.density).roundToInt()
            setPadding(padding, paddingTop, padding, paddingBottom)
        } else {
            contentDescription = context.getString(tab.title)
        }
        isBordered = false
        setOnClickListener { select(tab, afterRedraw = true) }
    }

    private fun word(tab: T) = InkButton(context).apply {
        if (showLabels) {
            setText(tab.title)
            maxLines = 1
            textScale = InkStyle.SECONDARY_SCALE
        } else {
            icon = tab.icon
            iconSizeDp = TAB_ICON_DP
            iconPosition = InkButton.IconPosition.START
            maxLines = 1
            textScale = InkStyle.SECONDARY_SCALE
            contentDescription = context.getString(tab.title)
        }
        isBordered = false
        isFillRounded = true
        isPlated = false
        cornerRadiusDp = FLOATING_HEIGHT_DP / 2
        minHeight = (FLOATING_HEIGHT_DP * resources.displayMetrics.density).roundToInt()
        if (showLabels) {
            val side = (FLOATING_WORD_PADDING_DP * resources.displayMetrics.density).roundToInt()
            setPadding(side, 0, side, 0)
        }
        setOnClickListener { select(tab, afterRedraw = true) }
    }

    /** Keeps the selected tab for the screen built again after this one; [savedSelection] reads it back. */
    fun saveSelection(outState: Bundle) {
        selected?.let { outState.putInt(STATE_SELECTED, tabs.indexOf(it)) }
    }

    fun savedSelection(savedInstanceState: Bundle?): T? = savedInstanceState?.getInt(STATE_SELECTED, -1)?.let(tabs::getOrNull)

    fun setBadge(tab: T, count: Int) {
        val button = buttons.getValue(tab)
        if (!floating || !showLabels) return run { button.badge = count.takeIf { it > 0 }?.toString() }
        val title = context.getString(tab.title)
        val text = if (count > 0) "$title $count" else title
        if (button.text.toString() == text) return
        button.text = text
        fittedForWidth = -1
    }

    fun select(tab: T, afterRedraw: Boolean = false) {
        if (tab == selected) return
        selected = tab
        buttons.forEach { (t, button) -> button.isSelected = t == tab }
        if (floating && !showLabels && namesChosen) buttons.forEach { (t, button) -> button.text = if (t == tab) context.getString(t.title) else null }
        // The animation callback runs before this frame's traversal and the post after it, so the new
        // selection reaches the panel before the tab's content is built.
        if (afterRedraw) postOnAnimation { post { if (selected == tab) onSelect(tab) } } else onSelect(tab)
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
        val scale = fittedRowScale(buttons.values, rowWidthPx, InkStyle.SECONDARY_SCALE)
        buttons.values.forEach { it.textScale = scale }
    }

    override fun onDraw(canvas: Canvas) {
        if (!floating) return canvas.drawRect(0f, 0f, width.toFloat(), linePx.toFloat(), line)
        val half = linePx / 2f
        outline.set(half, half, width - half, height - half)
        line.style = Paint.Style.STROKE
        line.strokeWidth = linePx.toFloat()
        canvas.drawRoundRect(outline, height / 2f, height / 2f, line)
        line.style = Paint.Style.FILL
    }

    companion object {
        const val PREF_LABELS = "tab_labels"
        const val LABELS_BY_DEFAULT = false
        const val PREF_CHOSEN_NAME = "tab_chosen_name"
        const val CHOSEN_NAME_BY_DEFAULT = true

        /** Centres a [floating] bar in a vertical LinearLayout, clear of the screen's edges and of the rows around it. */
        fun floatingLayoutParams(context: Context) = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            val margin = (FLOATING_MARGIN_DP * context.resources.displayMetrics.density).roundToInt()
            setMargins(margin, margin / 2, margin, 0)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        private const val STATE_SELECTED = "tab_bar_selected"
        private const val LABEL_PADDING_DP = 4f
        private const val TAB_PADDING_DP = 8f
        private const val TAB_ICON_DP = 24f
        private const val FLOATING_HEIGHT_DP = 40f
        private const val FLOATING_INSET_DP = 4f
        private const val FLOATING_MARGIN_DP = 12f
        private const val FLOATING_WORD_PADDING_DP = 14f
    }
}
