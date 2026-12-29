package io.github.andreygladkov.inkbrowser

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import kotlin.math.roundToInt

/** Stands in for a page that did not open, which the engine leaves white. */
@SuppressLint("ViewConstructor")
class FailureView(context: Context, onRetry: () -> Unit) : LinearLayout(context) {
    private var shown: Failure? = null
    private val site = InkTextView(context).apply { maxLines = 2 }
    private val reason = InkTextView(context).apply { textScale = InkStyle.SECONDARY_SCALE }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        isVisible = false
        setBackgroundColor(InkStyle.of(context).background)
        val side = (SIDE_DP * resources.displayMetrics.density).roundToInt()
        setPadding(side, side, side, side)
        addView(site)
        addView(reason, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = side; topMargin = side / 2 })
        addView(InkButton(context).apply {
            text = context.getString(R.string.retry)
            setOnClickListener { onRetry() }
        }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun show(failure: Failure?) {
        if (failure == shown) return
        shown = failure
        isVisible = failure != null
        if (failure == null) return
        site.text = InkDisplay.hostOf(failure.url) ?: failure.url
        reason.setText(failure.reason)
    }

    private companion object {
        const val SIDE_DP = 24f
    }
}
