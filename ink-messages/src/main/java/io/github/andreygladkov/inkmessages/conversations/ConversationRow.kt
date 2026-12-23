package io.github.andreygladkov.inkmessages.conversations

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.view.Gravity
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.haptics.Haptics
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkTitleView
import io.github.andreygladkov.ink.ui.iconButton
import kotlin.math.roundToInt

class ConversationRow(context: Context) : LinearLayout(context) {
    private val baseStyle = InkStyle.of(context)
    private val haptics by lazy { Haptics.of(context) }
    private val density = resources.displayMetrics.density
    private val plate = Paint().apply { isAntiAlias = false }

    val title = InkTitleView(context, maxTitleLines = 1).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    val date = InkTextView(context).apply { textScale = InkStyle.SECONDARY_SCALE }
    val preview = InkTextView(context).apply {
        textScale = InkStyle.SECONDARY_SCALE
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private val check = iconButton(context, R.drawable.ic_check_box_blank, "").apply {
        minHeight = 0
        paddingDp = CHECK_PADDING_DP
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isVisible = false
    }

    /** Null while nothing is being picked. */
    var picked: Boolean? = null
        set(value) {
            field = value
            check.isVisible = value != null
            check.icon = if (value == true) R.drawable.ic_check_box else R.drawable.ic_check_box_blank
        }

    var isUnread: Boolean = false
        set(value) {
            field = value
            listOf(title, date, preview).forEach { it.isBold = value }
        }

    init {
        setWillNotDraw(false)
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        isFocusable = true
        val horizontal = dp(InkButton.PADDING_DP)
        val vertical = dp(ROW_PADDING_DP)
        setPadding(horizontal, vertical, horizontal, vertical)
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                addView(date, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = dp(DATE_GAP_DP) })
            })
            addView(preview, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(check, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = dp(DATE_GAP_DP) })
        applyPressed()
    }

    override fun setPressed(pressed: Boolean) {
        if (pressed && !isPressed && isClickable) haptics.perform(HapticChannel.BUTTONS)
        super.setPressed(pressed)
        applyPressed()
    }

    private fun applyPressed() {
        val style = if (isPressed) baseStyle.copy(inverted = !baseStyle.inverted) else baseStyle
        plate.color = style.background
        invalidate()
        listOf(title, date, preview, check).forEach { it.style = style }
    }

    override fun onDraw(canvas: Canvas) {
        val radius = baseStyle.cornerRadiusDp * density
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, plate)
    }

    private fun dp(value: Float) = (value * density).roundToInt()

    private companion object {
        const val DATE_GAP_DP = 8f
        const val CHECK_PADDING_DP = 4f

        // Ten rows of a name and a one-line preview fill a page of the Hisense A9.
        const val ROW_PADDING_DP = 4f
    }
}
