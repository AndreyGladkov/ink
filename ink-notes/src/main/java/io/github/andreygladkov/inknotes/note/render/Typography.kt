package io.github.andreygladkov.inknotes.note.render

import android.content.Context
import android.util.TypedValue
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

class Typography(
    val textPx: Float,
    val weight: Int,
    val foreground: Int,
    val background: Int,
    val lineSpacing: Float,
    private val density: Float,
) {
    val linePx: Int get() = px(InkStyle.LINE_DP).coerceAtLeast(1)
    val itemGap: Int get() = (textPx * 0.3f).roundToInt()
    val paragraphGap: Int get() = (textPx * 0.7f).roundToInt()
    val sectionGap: Int get() = (textPx * 1.2f).roundToInt()
    val listIndent: Int get() = (textPx * 1.5f).roundToInt()
    val quoteInset: Int get() = px(QUOTE_INSET_DP)
    val framePadding: Int get() = px(FRAME_PADDING_DP)
    val cellPadding: Int get() = px(CELL_PADDING_DP)

    fun gap(gap: Gap) = when (gap) {
        Gap.NONE -> 0
        Gap.ITEM -> itemGap
        Gap.PARAGRAPH -> paragraphGap
        Gap.SECTION -> sectionGap
    }

    private fun px(dp: Float) = (dp * density).roundToInt()

    companion object {
        const val BOLD_WEIGHT = InkStyle.BOLD_WEIGHT
        private const val QUOTE_INSET_DP = 14f
        private const val FRAME_PADDING_DP = 10f
        private const val CELL_PADDING_DP = 6f

        fun headingScale(level: Int) = when (level) {
            1 -> 1.5f
            2 -> 1.3f
            3 -> 1.15f
            else -> 1f
        }

        fun of(context: Context): Typography {
            val style = InkStyle.of(context)
            val reading = ReadingStyle.of(context)
            val metrics = context.resources.displayMetrics
            return Typography(
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, reading.textSizeSp, metrics),
                style.weight, style.foreground, style.background, reading.lineSpacing, metrics.density,
            )
        }
    }
}
