package io.github.andreygladkov.inkmusic.sound

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Checkable
import android.widget.LinearLayout
import android.widget.Switch
import io.github.andreygladkov.ink.eink.InkPixels
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkTextView
import kotlin.math.roundToInt

class OnOffSwitch(context: Context, title: String, isOn: Boolean, private val onChange: (Boolean) -> Unit) : LinearLayout(context), Checkable {
    private val density = resources.displayMetrics.density
    private val mark = Mark(context)
    private var isOn = isOn

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = px(ROW_DP)
        isClickable = true
        isFocusable = true
        contentDescription = title
        addView(InkTextView(context).apply {
            text = title
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(mark, LayoutParams(px(TRACK_WIDTH_DP), px(TRACK_HEIGHT_DP)))
        setOnClickListener {
            toggle()
            onChange(this.isOn)
        }
    }

    override fun isChecked() = isOn

    override fun setChecked(checked: Boolean) {
        if (checked == isOn) return
        isOn = checked
        mark.invalidate()
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED)
    }

    override fun toggle() = setChecked(!isOn)

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = Switch::class.java.name
        info.isCheckable = true
        info.isChecked = isOn
    }

    private fun px(dp: Float) = (dp * density).roundToInt()

    private inner class Mark(context: Context) : View(context) {
        private val inkStyle = InkStyle.of(context)
        private val line = px(InkStyle.LINE_DP).coerceAtLeast(1).toFloat()
        private val ink = Paint().apply {
            isAntiAlias = false
            color = inkStyle.foreground
        }
        private val paper = Paint().apply {
            isAntiAlias = false
            color = inkStyle.background
        }

        override fun onDraw(canvas: Canvas) {
            if (InkPixels.isOn) return drawPixels(canvas)
            val radius = height / 2f
            val w = width.toFloat()
            val h = height.toFloat()
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, ink)
            if (!isOn) canvas.drawRoundRect(line, line, w - line, h - line, radius - line, radius - line, paper)
            val knob = radius - line * 2
            val center = if (isOn) w - radius else radius
            canvas.drawCircle(center, radius, knob, if (isOn) paper else ink)
        }

        private fun drawPixels(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            InkPixels.drawRect(canvas, 0f, 0f, w, h, line, ink)
            if (!isOn) InkPixels.drawRect(canvas, line, line, w - line, h - line, line, paper)
            val knob = h - line * 4
            val left = if (isOn) w - line * 2 - knob else line * 2
            InkPixels.drawRect(canvas, left, line * 2, left + knob, line * 2 + knob, line, if (isOn) paper else ink)
        }
    }

    private companion object {
        const val ROW_DP = 56f
        const val TRACK_WIDTH_DP = 56f
        const val TRACK_HEIGHT_DP = 32f
    }
}
