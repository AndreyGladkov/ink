package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.PopupWindow
import androidx.annotation.DrawableRes
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/**
 * With [confirm] the action runs only on a second tap, on that question in place of [label]. An e-ink panel shows the
 * question late, so a tap that comes before it could be read is taken for a repeat of the first.
 */
class InkAction(@DrawableRes val icon: Int, val label: String, val confirm: String? = null, val onClick: () -> Unit) {
    /** A mode that is switched on is shown inverted in the block. */
    var isOn = false
}

/**
 * The secondary actions of a screen in one place of its page row: a single action is its own icon there, and more
 * open in a block above the row. A single action with a question opens the block too, to ask it. The button of a block
 * whose actions are the answers to one question, such as what of a series to delete, is that question's own [blockIcon].
 */
class InkActionMenu(
    context: Context,
    @DrawableRes private val blockIcon: Int = R.drawable.ic_more,
    private val blockLabel: String = context.getString(R.string.more_actions),
) : InkButton(context) {
    private val density = resources.displayMetrics.density
    private var popup: PopupWindow? = null

    var actions: List<InkAction> = emptyList()
        set(value) {
            field = value
            val single = value.singleOrNull()
            icon = single?.icon ?: blockIcon
            minWidth = (MIN_HEIGHT_DP * density).roundToInt()
            contentDescription = single?.label ?: blockLabel
        }

    /** Keeps the button inverted while something one of its actions started is still going on. */
    var isBusy = false
        set(value) {
            field = value
            isSelected = value || popup != null
        }

    init {
        iconSizeDp = ICON_DP
        isBordered = false
        setOnClickListener {
            val single = actions.singleOrNull()
            if (single != null && single.confirm == null) single.onClick() else open()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        popup?.dismiss()
    }

    private fun open() {
        if (actions.isEmpty()) return
        open(actions)
    }

    private fun open(shown: List<InkAction>) {
        val block = fitting(shown)
        val margin = (MARGIN_DP * density).roundToInt()
        isSelected = true
        popup = PopupWindow(block, block.measuredWidth, block.measuredHeight, true).apply {
            animationStyle = 0
            setOnDismissListener {
                popup = null
                this@InkActionMenu.isSelected = isBusy
            }
            val isAtStart = this@InkActionMenu.left + ((this@InkActionMenu.parent as? View)?.left ?: 0) == 0
            showAsDropDown(this@InkActionMenu, if (isAtStart) margin else -margin, -(this@InkActionMenu.height + block.measuredHeight + margin / 2),
                if (isAtStart) Gravity.START else Gravity.END)
        }
    }

    /** What does not fit over the row waits behind the last line of the block. */
    private fun fitting(shown: List<InkAction>): View {
        val room = roomAbove()
        val whole = block(shown.map { row(it, isAsking = actions.size == 1) })
        if (whole.measuredHeight <= room || shown.size <= 2) return whole
        return (shown.size - 1 downTo 1).firstNotNullOfOrNull { count ->
            val rest = InkAction(R.drawable.ic_more, context.getString(R.string.more_rest)) { open(shown.drop(count)) }
            block((shown.take(count) + rest).map { row(it, isAsking = false) }).takeIf { it.measuredHeight <= room || count == 1 }
        } ?: whole
    }

    private fun block(rows: List<View>) = InkActionBlock(context, rows).apply { measure(atMost(roomAcross()), MeasureSpec.UNSPECIFIED) }

    private fun roomAcross() = rootView.width - 2 * (MARGIN_DP * density).roundToInt()

    private fun atMost(width: Int) = MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST)

    private fun roomAbove(): Int {
        val at = IntArray(2).also(::getLocationInWindow)
        val bars = rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())?.top ?: 0
        return at[1] - bars - (MARGIN_DP * density).roundToInt() / 2
    }

    private fun row(action: InkAction, isAsking: Boolean) = InkButton(context).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        icon = action.icon
        iconSizeDp = ICON_DP
        iconPosition = IconPosition.START
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        isBordered = false
        isSelected = action.isOn
        val run = {
            popup?.dismiss()
            action.onClick()
        }
        if (action.confirm == null || isAsking) {
            text = action.confirm ?: action.label
            setOnClickListener { run() }
        } else {
            text = action.confirm
            measure(atMost(roomAcross() - 2 * InkActionBlock.insetPx(density)), MeasureSpec.UNSPECIFIED)
            val askingWidth = measuredWidth
            val askingHeight = measuredHeight
            text = action.label
            minWidth = maxOf(minWidth, askingWidth)
            minHeight = maxOf(minHeight, askingHeight)
            var askedAt: Long? = null
            setOnClickListener {
                val now = SystemClock.uptimeMillis()
                val asked = askedAt
                if (asked != null) {
                    if (now - asked >= READ_MS) run()
                    return@setOnClickListener
                }
                askedAt = now
                text = action.confirm
            }
        }
    }

    private companion object {
        const val ICON_DP = 24f
        const val MARGIN_DP = 12f
        const val READ_MS = 700L
    }
}

private class InkActionBlock(context: Context, rows: List<View>) : LinearLayout(context) {
    private val style = InkStyle.of(context)
    private val linePx = linePx(resources.displayMetrics.density)
    private val paint = Paint().apply { isAntiAlias = false }

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
        val inset = insetPx(resources.displayMetrics.density)
        setPadding(inset, inset, inset, inset)
        dividerDrawable = DottedDrawable(context)
        showDividers = SHOW_DIVIDER_MIDDLE
        rows.forEach(::addView)
    }

    override fun onDraw(canvas: Canvas) {
        val radius = style.cornerRadiusDp * resources.displayMetrics.density
        paint.color = style.foreground
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
        paint.color = style.background
        val line = linePx.toFloat()
        val inner = (radius - line).coerceAtLeast(0f)
        canvas.drawRoundRect(line, line, width - line, height - line, inner, inner, paint)
        super.onDraw(canvas)
    }

    companion object {
        private const val INSET_DP = 4f

        private fun linePx(density: Float) = (InkStyle.LINE_DP * density).roundToInt().coerceAtLeast(1)

        /** The border and the room inside it, on each side of the rows. */
        fun insetPx(density: Float) = linePx(density) + (INSET_DP * density).roundToInt()
    }
}
