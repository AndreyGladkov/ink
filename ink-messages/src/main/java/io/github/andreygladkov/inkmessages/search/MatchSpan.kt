package io.github.andreygladkov.inkmessages.search

import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.eink.StemFit

class MatchSpan : MetricAffectingSpan() {
    override fun updateDrawState(paint: TextPaint) = updateMeasureState(paint)

    override fun updateMeasureState(paint: TextPaint) {
        paint.typeface = StemFit.typeface(paint.textSize, InkStyle.BOLD_WEIGHT)
    }
}
