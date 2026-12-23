package io.github.andreygladkov.inkphone.dialer

import android.annotation.SuppressLint
import android.content.Context
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.MotionEvent
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.ui.InkButton
import kotlin.math.roundToInt

class DialPad(context: Context, private val listener: Listener) : LinearLayout(context) {
    private val keys = mutableMapOf<Char, InkButton>()

    var showsCyrillic = true
        set(value) {
            if (field == value) return
            field = value
            if (height > 0) labelStyle = fittingStyle(width, height)
            relabel()
        }
    private var labelStyle: LabelStyle = LabelStyle.Stacked

    private sealed interface LabelStyle {
        data object Stacked : LabelStyle
        data class Inline(val lettersScale: Float) : LabelStyle
        data object Digit : LabelStyle
    }

    interface Listener {
        fun onKeyDown(key: Char) {}
        fun onKeyUp(key: Char) {}
        fun onKeyLongPress(key: Char): Boolean = false
    }

    init {
        orientation = VERTICAL
        val gap = (GAP_DP * resources.displayMetrics.density).roundToInt()
        ROWS.forEachIndexed { rowIndex, row ->
            addView(LinearLayout(context).apply {
                orientation = HORIZONTAL
                row.forEachIndexed { index, key ->
                    addView(key(key), LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { if (index > 0) marginStart = gap })
                }
            }, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply { if (rowIndex > 0) topMargin = gap })
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val style = fittingStyle(w, h)
        if (style == labelStyle) return
        labelStyle = style
        post(::relabel)
    }

    /** A key too short for the letters under the digit has them beside it, and one too narrow for that keeps the digit alone. */
    private fun fittingStyle(w: Int, h: Int): LabelStyle {
        val key = keys.values.first()
        val keyGap = (GAP_DP * resources.displayMetrics.density).roundToInt()
        val keyHeight = (h - (ROWS.size - 1) * keyGap) / ROWS.size
        val keyWidth = (w - (ROWS.first().length - 1) * keyGap) / ROWS.first().length
        val gap = 2 * (LABEL_GAP_DP * resources.displayMetrics.density).roundToInt()
        val stackedHeight = key.paint.fontSpacing * (InkStyle.TITLE_SCALE + LETTERS_SCALE)
        return when {
            stackedHeight <= keyHeight - gap -> LabelStyle.Stacked
            else -> INLINE_LETTERS_SCALES.map(LabelStyle::Inline).firstOrNull { inlineLabelsFit(it, keyWidth - gap) }
                ?: if (stackedHeight <= keyHeight) LabelStyle.Stacked else LabelStyle.Digit
        }
    }

    private fun inlineLabelsFit(style: LabelStyle.Inline, roomPx: Int) = keys.all { (key, button) ->
        Layout.getDesiredWidth(label(key, style), button.paint) <= roomPx
    }

    private fun relabel() = keys.forEach { (key, button) -> button.text = label(key) }

    @SuppressLint("ClickableViewAccessibility")
    private fun key(key: Char) = InkButton(context).apply {
        hapticChannel = HapticChannel.KEYS
        text = label(key)
        contentDescription = key.toString()
        paddingDp = 0f
        minHeight = 0
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> listener.onKeyDown(key)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> listener.onKeyUp(key)
            }
            false
        }
        setOnLongClickListener { listener.onKeyLongPress(key) }
        keys[key] = this
    }

    private fun label(key: Char, style: LabelStyle = labelStyle): CharSequence {
        val letters = when (key) {
            '0' -> "+"
            else -> T9.lettersFor(key).let { all ->
                val latin = all.filter { it in 'a'..'z' }.uppercase()
                val cyrillic = if (showsCyrillic) all.filter { it !in 'a'..'z' && it != 'ё' }.uppercase() else ""
                listOf(latin, cyrillic).filter { it.isNotEmpty() }.joinToString(" ")
            }
        }
        val text = SpannableStringBuilder(key.toString())
        text.setSpan(RelativeSizeSpan(InkStyle.TITLE_SCALE), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val lettersScale = when (style) {
            LabelStyle.Stacked -> LETTERS_SCALE
            is LabelStyle.Inline -> style.lettersScale
            LabelStyle.Digit -> return text
        }
        if (style is LabelStyle.Inline && letters.isEmpty()) return text
        text.append(if (style == LabelStyle.Stacked) '\n' else ' ')
        val start = text.length
        text.append(letters.ifEmpty { " " })
        text.setSpan(RelativeSizeSpan(lettersScale), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text
    }

    private companion object {
        const val GAP_DP = 6f
        const val LETTERS_SCALE = 0.6f
        const val LABEL_GAP_DP = 4f
        val INLINE_LETTERS_SCALES = listOf(LETTERS_SCALE, 0.55f, 0.5f)
        val ROWS = listOf("123", "456", "789", "*0#")
    }
}
