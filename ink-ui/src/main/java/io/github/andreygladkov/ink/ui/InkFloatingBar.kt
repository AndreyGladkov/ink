package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/**
 * A rounded block of icon buttons centred above the page row, for a screen with no tabs: what it shows, such as the
 * current list or city, is named on a filled button there, and the screen needs no header.
 */
class InkFloatingBar(context: Context) : LinearLayout(context) {
    private val outline = FloatingOutline(context)

    var maxWidth = Int.MAX_VALUE

    init {
        orientation = HORIZONTAL
        setWillNotDraw(false)
        val inset = (FloatingOutline.INSET_DP * resources.displayMetrics.density).roundToInt()
        setPadding(inset, inset, inset, inset)
    }

    fun add(@DrawableRes icon: Int, description: String, onClick: () -> Unit): InkButton = FloatingOutline.item(context).apply {
        this.icon = icon
        contentDescription = description
        setOnClickListener { onClick() }
    }.also { addView(it, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)) }

    /** Names [button] and fills it, as the chosen tab is; without a name it is a plain icon again. */
    fun name(button: InkButton, name: String?) {
        button.text = name
        button.isSelected = !name.isNullOrEmpty()
    }

    /** Icons keep their full size and a name, such as a long city name, gets only what is left and is cut short. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val buttons = (0 until childCount).map(::getChildAt).filterIsInstance<InkButton>().filter { it.visibility != GONE }
        val (named, icons) = buttons.partition { !it.text.isNullOrEmpty() }
        icons.forEach { it.maxWidth = Int.MAX_VALUE }
        if (named.isNotEmpty() && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            val iconsWidth = icons.sumOf { it.measure(unspecified, unspecified); it.measuredWidth }
            val left = minOf(MeasureSpec.getSize(widthMeasureSpec), maxWidth) - paddingLeft - paddingRight - iconsWidth
            named.forEach { it.maxWidth = (left / named.size).coerceAtLeast(0) }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onDraw(canvas: Canvas) = outline.draw(canvas, this)

    companion object {
        /** Centres a floating block in a vertical LinearLayout, clear of the screen's edges and of the rows around it. */
        fun layoutParams(context: Context) = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            val margin = (FloatingOutline.MARGIN_DP * context.resources.displayMetrics.density).roundToInt()
            setMargins(margin, margin / 2, margin, 0)
            gravity = Gravity.CENTER_HORIZONTAL
        }
    }
}

/** What floating tabs and other floating blocks share: their rounded outline and the look of their buttons. */
internal class FloatingOutline(context: Context) {
    private val linePx = (InkStyle.LINE_DP * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
    private val rect = RectF()
    private val paint = Paint().apply {
        isAntiAlias = false
        color = InkStyle.of(context).foreground
        style = Paint.Style.STROKE
        strokeWidth = linePx.toFloat()
    }

    fun draw(canvas: Canvas, view: View) {
        val half = linePx / 2f
        rect.set(half, half, view.width - half, view.height - half)
        canvas.drawRoundRect(rect, view.height / 2f, view.height / 2f, paint)
    }

    companion object {
        const val HEIGHT_DP = 40f
        const val INSET_DP = 4f
        const val MARGIN_DP = 12f
        private const val ICON_DP = 24f

        /** A button filled whole while chosen, and with its icon and name side by side when it has a name. */
        fun item(context: Context) = InkButton(context).apply {
            iconSizeDp = ICON_DP
            iconPosition = InkButton.IconPosition.START
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textScale = InkStyle.SECONDARY_SCALE
            isBordered = false
            isFillRounded = true
            isPlated = false
            cornerRadiusDp = HEIGHT_DP / 2
            minHeight = (HEIGHT_DP * resources.displayMetrics.density).roundToInt()
        }
    }
}
