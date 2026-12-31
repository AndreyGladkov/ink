package io.github.andreygladkov.ink.ui

import android.annotation.SuppressLint
import android.content.Context
import android.text.Spanned
import androidx.annotation.DrawableRes
import androidx.core.text.buildSpannedString
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import kotlin.math.roundToInt

/** A page number that is a button for [onClick], marked by a small icon under it unless [InkPagedList.PREF_NUMBER_ICON] is off. */
@SuppressLint("ViewConstructor")
class InkPageNumber(context: Context, @DrawableRes private val actionIcon: Int, description: String, onClick: () -> Unit) : InkButton(context) {
    private val keepsIcon = context.inkPrefs().getBoolean(InkPagedList.PREF_NUMBER_ICON, true)

    private var shownMark = 0

    init {
        textScale = InkStyle.SECONDARY_SCALE
        isBordered = false
        isFillRounded = true
        icon = actionIcon
        iconPosition = IconPosition.BOTTOM
        iconSizeDp = ICON_DP
        paddingDp = PADDING_DP
        val sides = (SIDE_PADDING_DP * resources.displayMetrics.density).roundToInt()
        setPadding(sides, paddingTop, sides, paddingBottom)
        minHeight = 0
        contentDescription = description
        setOnClickListener { onClick() }
    }

    /** Without a page number in it the button would be empty and its action could not be found, so the icon stays then. A [mark] is an icon before the number that tells something of the page. */
    fun show(number: CharSequence, @DrawableRes mark: Int = 0) {
        val label = if (mark == 0) number else marked(number, mark)
        if (shownMark != mark || text.toString() != label.toString()) text = label
        shownMark = mark
        val shownIcon = if (keepsIcon || number.isEmpty()) actionIcon else 0
        if (icon != shownIcon) icon = shownIcon
    }

    private fun marked(number: CharSequence, @DrawableRes mark: Int) = buildSpannedString {
        append(MARK_PLACE, IconSpan(context, mark), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (number.isNotEmpty()) append(MARK_GAP).append(number)
    }

    private companion object {
        const val MARK_PLACE = "\uFFFC"
        const val MARK_GAP = "\u00A0"
        const val ICON_DP = 16f
        const val PADDING_DP = 6f
        const val SIDE_PADDING_DP = 16f
    }
}
