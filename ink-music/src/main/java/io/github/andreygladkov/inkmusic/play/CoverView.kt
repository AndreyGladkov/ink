package io.github.andreygladkov.inkmusic.play

import android.content.Context
import android.view.View
import android.widget.ImageView
import kotlin.math.min

/** Takes the height it is offered up to [maxPx], so on a small screen it gives way to the text around it; left less than [minPx], it is not shown at all. */
class CoverView(context: Context, private val minPx: Int, private val maxPx: Int, private val onSized: (Int) -> Unit) : ImageView(context) {
    init {
        scaleType = ScaleType.CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = min(MeasureSpec.getSize(heightMeasureSpec), maxPx)
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), if (height < minPx) 0 else height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (h != oldh) onSized(min(w, h))
    }
}
