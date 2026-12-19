package io.github.andreygladkov.inkphone.dialer

import android.annotation.SuppressLint
import android.content.Context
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
            relabel()
        }
    private var showsLetters = true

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

    /** A key too short for the digit and its letters keeps the digit alone. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val key = keys.values.firstOrNull() ?: return
        val keyHeight = (h - (ROWS.size - 1) * (GAP_DP * resources.displayMetrics.density).roundToInt()) / ROWS.size
        val fits = key.paint.fontSpacing * (InkStyle.TITLE_SCALE + LETTERS_SCALE) <= keyHeight - key.paddingTop - key.paddingBottom
        if (fits == showsLetters) return
        showsLetters = fits
        post(::relabel)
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

    private fun label(key: Char): CharSequence {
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
        if (!showsLetters) return text
        text.append('\n')
        val start = text.length
        text.append(letters.ifEmpty { " " })
        text.setSpan(RelativeSizeSpan(LETTERS_SCALE), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text
    }

    private companion object {
        const val GAP_DP = 6f
        const val LETTERS_SCALE = 0.6f
        val ROWS = listOf("123", "456", "789", "*0#")
    }
}
