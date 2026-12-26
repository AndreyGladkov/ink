package io.github.andreygladkov.inkbrowser.prompts

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkScrollPager
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

/** A block at the bottom of the screen: [content], turned by pages when it is taller than the room, over its two answers. */
@SuppressLint("ViewConstructor")
class PromptSheet(context: Context, content: View, isPadded: Boolean, @StringRes confirm: Int?, @StringRes cancel: Int?, onConfirm: () -> Unit, onCancel: () -> Unit) : LinearLayout(context) {
    private val scroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        addView(content)
    }
    private val pager = InkScrollPager(context, scroll).apply { visibility = GONE }

    init {
        orientation = VERTICAL
        isClickable = true
        setBackgroundColor(InkStyle.of(context).background)
        val padding = (PADDING_DP * resources.displayMetrics.density).roundToInt()
        if (isPadded) content.setPadding(padding, padding, padding, padding)
        addView(InkHeader.line(context))
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 1f))
        addView(pager, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(InkHeader.line(context))
        addView(LinearLayout(context).apply {
            confirm?.let { addView(answer(InkR.drawable.ic_check, it, onConfirm)) }
            addView(View(context), LayoutParams(0, 1, 1f))
            cancel?.let { addView(answer(InkR.drawable.ic_close, it, onCancel)) }
        })
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (!pager.isVisible && scroll.getChildAt(0).height > scroll.height) post { pager.isVisible = true }
    }

    private fun answer(icon: Int, @StringRes label: Int, onClick: () -> Unit) = InkButton(context).apply {
        text = context.getString(label)
        this.icon = icon
        iconPosition = InkButton.IconPosition.START
        isBordered = false
        maxLines = 1
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private companion object {
        const val PADDING_DP = 16f
    }
}
