package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.Checkable
import android.widget.LinearLayout
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/** A setting that is on or off: its title, and a switch at the end that the whole row turns. */
class InkToggleRow(
    context: Context,
    title: String,
    checked: Boolean,
    private val onChange: (Boolean) -> Unit,
) : LinearLayout(context), Checkable {
    private val switch = Switch(context)
    private var checked = checked

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val density = resources.displayMetrics.density
        minimumHeight = (InkButton.MIN_HEIGHT_DP * density).roundToInt()
        isClickable = true
        isFocusable = true
        addView(InkTextView(context).apply { text = title }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(switch, LayoutParams((SWITCH_WIDTH_DP * density).roundToInt(), (SWITCH_HEIGHT_DP * density).roundToInt()).apply {
            marginStart = (GAP_DP * density).roundToInt()
        })
        contentDescription = title
        show()
        setOnClickListener { toggle() }
    }

    override fun isChecked() = checked

    override fun setChecked(checked: Boolean) {
        if (checked == this.checked) return
        this.checked = checked
        show()
        onChange(checked)
    }

    override fun toggle() = setChecked(!checked)

    private fun show() {
        stateDescription = context.getString(if (checked) R.string.on else R.string.off)
        switch.invalidate()
    }

    /** Off is an outlined track with a black knob at its start; on is a filled track with a white knob at its end. */
    private inner class Switch(context: Context) : View(context) {
        private val style = InkStyle.of(context)
        private val line = (InkStyle.LINE_DP * resources.displayMetrics.density).roundToInt().coerceAtLeast(1).toFloat()
        private val inset = KNOB_INSET_DP * resources.displayMetrics.density
        private val paint = Paint().apply { isAntiAlias = false }
        private val track = RectF()

        override fun onDraw(canvas: Canvas) {
            val radius = height / 2f
            track.set(line / 2, line / 2, width - line / 2, height - line / 2)
            paint.color = style.foreground
            paint.style = if (checked) Paint.Style.FILL else Paint.Style.STROKE
            paint.strokeWidth = line
            canvas.drawRoundRect(track, radius, radius, paint)
            val knob = radius - inset
            paint.style = Paint.Style.FILL
            paint.color = if (checked) style.background else style.foreground
            canvas.drawCircle(if (checked) width - radius else radius, radius, knob, paint)
        }
    }

    private companion object {
        const val SWITCH_WIDTH_DP = 52f
        const val SWITCH_HEIGHT_DP = 30f
        const val KNOB_INSET_DP = 5f
        const val GAP_DP = 12f
    }
}
