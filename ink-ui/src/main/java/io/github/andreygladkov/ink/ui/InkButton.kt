package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.eink.MonochromeIcons
import io.github.andreygladkov.ink.eink.StemFit
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.haptics.Haptics
import kotlin.math.roundToInt

open class InkButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : InkTextView(context, attrs) {
    enum class IconPosition { TOP, START, BOTTOM }

    var hapticChannel: HapticChannel = HapticChannel.BUTTONS
    var borderDp = InkStyle.LINE_DP
        set(value) {
            field = value
            borderPx = (value * density).roundToInt().coerceAtLeast(1)
            invalidate()
        }
    var isBordered: Boolean = true
        set(value) {
            field = value
            invalidate()
        }
    var isFillRounded: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var isJoinedStart: Boolean = false
        set(value) {
            field = value
            invalidate()
        }
    var isJoinedEnd: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    @DrawableRes
    var icon: Int = 0
        set(value) {
            field = value
            updateIconPadding()
            invalidate()
        }

    var iconPosition: IconPosition = IconPosition.TOP
        set(value) {
            field = value
            updateIconPadding()
            invalidate()
        }

    var iconSizeDp: Float = ICON_DP
        set(value) {
            field = value
            updateIconPadding()
            invalidate()
        }

    var badge: String? = null
        set(value) {
            field = value
            invalidate()
        }

    /** Off to invert the whole button where [placePlate] would invert only a plate around its icon and label. */
    var isPlated: Boolean = true

    var cornerRadiusDp: Float? = null
        set(value) {
            field = value
            invalidate()
        }

    private val haptics by lazy { Haptics.of(context) }
    private val density = resources.displayMetrics.density
    private val fill = Paint().apply { isAntiAlias = false }
    private val shape = Path()
    private val cornerRadii = FloatArray(8)
    private var borderPx = (InkStyle.LINE_DP * density).roundToInt().coerceAtLeast(1)
    var paddingDp: Float = PADDING_DP
        set(value) {
            field = value
            setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
            updateIconPadding()
            invalidate()
        }
    private val paddingPx get() = (paddingDp * density).roundToInt()
    private val plate = RectF()
    private val iconGapPx = (ICON_GAP_DP * density).roundToInt()
    private val iconSizePx get() = (iconSizeDp * density).roundToInt()
    private val radiusPx get() = ((cornerRadiusDp ?: style.cornerRadiusDp) * density).roundToInt().toFloat()

    private val hasLabel get() = icon != 0 && !text.isNullOrEmpty()

    protected open val invertsWhilePressed: Boolean get() = true

    private val isInverted get() = (isPressed && invertsWhilePressed) || isSelected

    override val textColor: Int get() = if (isInverted) style.background else style.foreground

    init {
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
        minHeight = (MIN_HEIGHT_DP * density).roundToInt()
        background = null
    }

    override fun setPressed(pressed: Boolean) {
        if (pressed && !isPressed && isEnabled && isClickable) haptics.perform(hapticChannel)
        super.setPressed(pressed)
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        refreshTextColor()
        invalidate()
        joinedNeighbour(1)?.invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = if (isBordered || isFillRounded) radiusPx else 0f
        fill.color = style.foreground
        if (isInverted && placePlate(w, h)) {
            val plateRadius = minOf(radiusPx, plate.height() / 2)
            canvas.drawRoundRect(plate, plateRadius, plateRadius, fill)
        } else if (isInverted) {
            drawShape(canvas, 0f, 0f, w, h, radiusPx)
            if (joinedNeighbour(-1)?.isInverted == true) drawJoinLine(canvas, w, h)
        } else if (isBordered) {
            val b = borderPx.toFloat()
            drawShape(canvas, 0f, 0f, w, h, radius)
            fill.color = style.background
            drawShape(canvas, b, b, w - b, h - b, (radius - b).coerceAtLeast(0f))
        }
        if (icon != 0) drawIcon(canvas)
        super.onDraw(canvas)
    }

    /**
     * A lone icon, or one with a short label beside it, is inverted on a rounded plate around them rather than across
     * its whole touch area, so selected neighbours stay apart. A row stretched to its parent keeps the full fill.
     */
    private fun placePlate(w: Float, h: Float): Boolean {
        if (!isPlated || isBordered || icon == 0 || isJoinedStart || isJoinedEnd) return false
        val pad = PLATE_PADDING_DP * density
        if (!hasLabel) {
            val side = minOf(iconSizePx + 2 * pad, w, h)
            plate.set((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2)
            return true
        }
        if (iconPosition != IconPosition.START || layoutParams?.width != ViewGroup.LayoutParams.WRAP_CONTENT) return false
        val line = layout ?: return false
        val textRight = textLeft() + line.getLineWidth(0)
        val side = minOf(maxOf(iconSizePx, line.height) + 2 * pad, h)
        plate.set((startIconLeft() - pad).coerceAtLeast(0f), (h - side) / 2, (textRight + pad).coerceAtMost(w), (h + side) / 2)
        return true
    }

    private fun textLeft() = totalPaddingLeft + (layout?.getLineLeft(0) ?: 0f)

    private fun startIconLeft() = (textLeft().roundToInt() - iconSizePx - iconGapPx).coerceAtLeast(paddingPx).toFloat()

    /** Two inverted neighbours would otherwise merge into one filled strip. */
    private fun drawJoinLine(canvas: Canvas, w: Float, h: Float) {
        val b = borderPx.toFloat()
        val left = if (layoutDirection == LAYOUT_DIRECTION_RTL) w - b else 0f
        fill.color = style.background
        canvas.drawRect(left, b, left + b, h - b, fill)
        fill.color = style.foreground
    }

    private fun joinedNeighbour(step: Int): InkButton? {
        if (!(if (step < 0) isJoinedStart else isJoinedEnd)) return null
        val row = parent as? ViewGroup ?: return null
        return row.getChildAt(row.indexOfChild(this) + step) as? InkButton
    }

    private fun drawShape(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, radius: Float) {
        if (!isJoinedStart && !isJoinedEnd) return canvas.drawRoundRect(left, top, right, bottom, radius, radius, fill)
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val leftRadius = if (if (isRtl) isJoinedEnd else isJoinedStart) 0f else radius
        val rightRadius = if (if (isRtl) isJoinedStart else isJoinedEnd) 0f else radius
        cornerRadii.fill(leftRadius, 0, 2)
        cornerRadii.fill(rightRadius, 2, 6)
        cornerRadii.fill(leftRadius, 6, 8)
        shape.rewind()
        shape.addRoundRect(left, top, right, bottom, cornerRadii, Path.Direction.CW)
        canvas.drawPath(shape, fill)
    }

    override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
        updateIconPadding()
    }

    private fun updateIconPadding() {
        if (paddingPx == 0) return
        val iconSpace = iconSizePx + iconGapPx
        val top = sideWithIcon(IconPosition.TOP, paddingTop)
        val bottom = sideWithIcon(IconPosition.BOTTOM, paddingBottom)
        val start = sideWithIcon(IconPosition.START, paddingLeft)
        if (top != paddingTop || start != paddingLeft || bottom != paddingBottom) setPadding(start, top, paddingRight, bottom)
        minWidth = if (icon != 0) iconSizePx + 2 * paddingPx else 0
    }

    private fun sideWithIcon(side: IconPosition, current: Int): Int {
        val withIcon = paddingPx + iconSizePx + iconGapPx
        return when {
            hasLabel && iconPosition == side -> withIcon
            current == withIcon -> paddingPx
            else -> current
        }
    }

    private fun drawIcon(canvas: Canvas) {
        val size = iconSizePx
        val bitmap = MonochromeIcons.bitmap(context, icon, size, textColor)
        val (left, top) = when {
            !hasLabel -> (width - size) / 2 to (height - size) / 2
            iconPosition == IconPosition.TOP -> (width - size) / 2 to paddingPx
            iconPosition == IconPosition.BOTTOM -> (width - size) / 2 to height - paddingPx - size
            else -> startIconLeft().roundToInt() to (height - size) / 2
        }
        canvas.drawBitmap(bitmap, left.toFloat(), top.toFloat(), null)
        badge?.let { drawBadge(canvas, it, left + size, top) }
    }

    private fun drawBadge(canvas: Canvas, label: String, centerX: Int, centerY: Int) {
        val radius = BADGE_RADIUS_DP * density
        val labelColor = if (isInverted) style.foreground else style.background
        val text = Paint().apply {
            isAntiAlias = false
            textSize = radius * BADGE_TEXT_TO_RADIUS
            typeface = StemFit.typeface(textSize, InkStyle.BOLD_WEIGHT)
            textAlign = Paint.Align.CENTER
            color = labelColor
        }
        val width = maxOf(radius * 2, text.measureText(label) + radius)
        fill.color = textColor
        canvas.drawRoundRect(centerX - width / 2, centerY - radius, centerX + width / 2, centerY + radius, radius, radius, fill)
        val baseline = centerY - (text.ascent() + text.descent()) / 2
        canvas.drawText(label, centerX.toFloat(), baseline.roundToInt().toFloat(), text)
    }

    companion object {
        const val PADDING_DP = 12f
        const val MIN_HEIGHT_DP = 56f
        private const val ICON_DP = 32f
        private const val ICON_GAP_DP = 4f
        private const val BADGE_RADIUS_DP = 10f
        private const val PLATE_PADDING_DP = 8f
        private const val BADGE_TEXT_TO_RADIUS = 1.4f
    }
}
