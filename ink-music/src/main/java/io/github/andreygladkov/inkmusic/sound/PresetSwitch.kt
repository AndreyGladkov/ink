package io.github.andreygladkov.inkmusic.sound

import android.content.Context
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmusic.R
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

/** Arrows that step through the presets in a ring, the way an old hi-fi did: each step plays at once, so the user listens while choosing. */
class PresetSwitch(
    context: Context,
    private val presets: List<Pair<Int, String>>,
    current: Int,
    private val onChange: (Int) -> Unit,
) : LinearLayout(context) {
    private val name: InkButton
    private var index = presets.indexOfFirst { it.first == current }.coerceAtLeast(0)

    var preset: Int
        get() = presets[index].first
        set(value) {
            index = presets.indexOfFirst { it.first == value }.coerceAtLeast(0)
            name.text = presets[index].second
        }

    init {
        orientation = VERTICAL
        val density = resources.displayMetrics.density
        val gap = (GAP_DP * density).roundToInt()
        val sharedBorder = -(InkStyle.LINE_DP * density).roundToInt().coerceAtLeast(1)
        addView(InkTextView(context).apply {
            setText(R.string.equalizer_preset)
            setPadding(0, gap * 3, 0, gap * 2)
        })
        val previous = arrow(InkR.drawable.ic_chevron_left, R.string.preset_previous, -1).apply { isJoinedEnd = true }
        name = InkButton(context).apply {
            text = presets[index].second
            maxLines = 1
            isClickable = false
            isJoinedStart = true
            isJoinedEnd = true
        }
        val next = arrow(InkR.drawable.ic_chevron_right, R.string.preset_next, 1).apply { isJoinedStart = true }
        val arrowWidth = (ARROW_DP * density).roundToInt()
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            isBaselineAligned = false
            addView(previous, LayoutParams(arrowWidth, LayoutParams.WRAP_CONTENT))
            addView(name, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = sharedBorder })
            addView(next, LayoutParams(arrowWidth, LayoutParams.WRAP_CONTENT).apply { marginStart = sharedBorder })
        })
    }

    private fun arrow(@DrawableRes icon: Int, @StringRes description: Int, step: Int) = InkButton(context).apply {
        this.icon = icon
        contentDescription = context.getString(description)
        setOnClickListener {
            index = Math.floorMod(index + step, presets.size)
            name.text = presets[index].second
            onChange(presets[index].first)
        }
    }

    private companion object {
        const val GAP_DP = 4f
        const val ARROW_DP = 64f
    }
}
