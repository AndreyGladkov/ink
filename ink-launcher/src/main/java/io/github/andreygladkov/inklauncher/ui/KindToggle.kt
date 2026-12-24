package io.github.andreygladkov.inklauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.CheckBox
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.eink.StemFit
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.haptics.Haptics
import io.github.andreygladkov.inklauncher.screentime.TimeKind
import kotlin.math.roundToInt

/** Shows or hides one kind of time in the charts: a box ticked while it is shown, the kind's fill, and its name. */
class KindToggle(context: Context, val kind: TimeKind, onToggle: (TimeKind, Boolean) -> Unit) : View(context) {
    private val look = InkStyle.of(context)
    private val density = resources.displayMetrics.density
    private val borderPx = (InkStyle.LINE_DP * density).roundToInt().coerceAtLeast(1)
    private val paddingPx = (PADDING_DP * density).roundToInt()
    private val haptics by lazy { Haptics.of(context) }
    private val fill = Paint().apply { isAntiAlias = false }
    private val tick = Path()
    private val name = context.getString(kind.label)
    private val text = TextPaint().apply {
        isAntiAlias = false
        color = look.foreground
    }
    private val names = TimeKind.entries.map { context.getString(it.label) }

    var isOn: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    init {
        isClickable = true
        contentDescription = name
        setOnClickListener { onToggle(kind, !isOn) }
    }

    private val box get() = (text.descent() - text.ascent()).roundToInt()

    private fun widthOf(name: String) = (box + paddingPx) * 2 + text.measureText(name).roundToInt() + 2 * paddingPx

    /** Fitted to the longest of the names, so the toggles beside each other keep one size. */
    private fun fitText(widthPx: Int) {
        SCALES.firstOrNull { scale ->
            text.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, look.textSizeSp * scale * InkStyle.SECONDARY_SCALE, resources.displayMetrics)
            text.typeface = StemFit.typeface(text.textSize, look.weight)
            names.maxOf(::widthOf) <= widthPx
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        fitText(if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE else MeasureSpec.getSize(widthMeasureSpec))
        setMeasuredDimension(resolveSize(widthOf(name), widthMeasureSpec), resolveSize(box + 2 * paddingPx, heightMeasureSpec))
    }

    override fun setPressed(pressed: Boolean) {
        if (pressed && !isPressed && isEnabled) haptics.perform(HapticChannel.BUTTONS)
        super.setPressed(pressed)
        invalidate()
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = CheckBox::class.java.name
        info.isCheckable = true
        info.isChecked = isOn
    }

    override fun onDraw(canvas: Canvas) {
        val ink = if (isPressed) look.background else look.foreground
        val paper = if (isPressed) look.foreground else look.background
        if (isPressed) {
            val radius = look.cornerRadiusDp * density
            fill.color = look.foreground
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fill)
        }
        val size = box.toFloat()
        val top = ((height - size) / 2).roundToInt().toFloat()
        var left = paddingPx.toFloat()
        drawBox(canvas, left, top, size, ink, paper)
        left += size + paddingPx
        canvas.drawTimeBar(left, top, left + size, top + size, kind, borderPx, ink, paper, fill)
        left += size + paddingPx
        text.color = ink
        canvas.drawText(name, left, (height / 2f - (text.ascent() + text.descent()) / 2).roundToInt().toFloat(), text)
    }

    private fun drawBox(canvas: Canvas, left: Float, top: Float, size: Float, ink: Int, paper: Int) {
        fill.color = ink
        canvas.drawRect(left, top, left + size, top + size, fill)
        fill.color = paper
        canvas.drawRect(left + borderPx, top + borderPx, left + size - borderPx, top + size - borderPx, fill)
        if (!isOn) return
        fill.color = ink
        fill.style = Paint.Style.STROKE
        fill.strokeWidth = borderPx * TICK_BORDERS
        tick.rewind()
        tick.moveTo(left + size * 0.22f, top + size * 0.52f)
        tick.lineTo(left + size * 0.42f, top + size * 0.72f)
        tick.lineTo(left + size * 0.78f, top + size * 0.3f)
        canvas.drawPath(tick, fill)
        fill.style = Paint.Style.FILL
    }

    private companion object {
        val SCALES = listOf(1f, 0.9f, 0.8f, 0.7f, 0.6f)
        const val PADDING_DP = 8f
        const val TICK_BORDERS = 1.5f
    }
}
