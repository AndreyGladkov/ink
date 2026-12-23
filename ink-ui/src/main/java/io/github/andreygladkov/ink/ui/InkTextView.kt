package io.github.andreygladkov.ink.ui

import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.TextView
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.eink.MonochromeEmoji
import io.github.andreygladkov.ink.eink.StemFit

open class InkTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : TextView(context, attrs) {
    var style: InkStyle = InkStyle.of(context)
        set(value) {
            field = value
            applyStyle()
        }

    var textScale: Float = 1f
        set(value) {
            field = value
            applyStyle()
        }

    var isBold: Boolean = false
        set(value) {
            field = value
            applyStyle()
        }

    /** Above zero, the largest [textScale] for a single line that shrinks until all of it fits the width. */
    var fittedScale: Float = 0f
        set(value) {
            field = value
            textScale = value
        }

    val drawnWeight: Int get() = if (isBold) maxOf(style.weight, InkStyle.BOLD_WEIGHT) else style.weight

    protected open val textColor: Int get() = style.foreground

    // TextView's constructor already calls overridable state callbacks, before this class's fields exist.
    private var isStyled = false

    init {
        isStyled = true
        includeFontPadding = false
        applyStyle()
    }

    private fun applyStyle() {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, style.textSizeSp * textScale)
        paint.isAntiAlias = false
        typeface = StemFit.typeface(textSize, drawnWeight)
        refreshTextColor()
    }

    override fun setText(text: CharSequence?, type: BufferType?) {
        val lengthBefore = if (isStyled) length() else 0
        super.setText(if (isStyled) MonochromeEmoji.apply(context, text) else text, type)
        // A TextView of a fixed width skips the measuring when only its text changes.
        if (isStyled && fittedScale > 0f && length() != lengthBefore) requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (fittedScale > 0f && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val scale = fittedLineScale(MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight, fittedScale)
            if (scale != textScale) textScale = scale
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    protected fun refreshTextColor() {
        if (!isStyled) return
        setTextColor(textColor)
        setHintTextColor(textColor)
        setLinkTextColor(textColor)
    }
}
