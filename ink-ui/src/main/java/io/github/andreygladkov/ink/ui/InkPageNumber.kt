package io.github.andreygladkov.ink.ui

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.DrawableRes
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import kotlin.math.roundToInt

/** A page number that is a button for [onClick], marked by a small icon under it unless [InkPagedList.PREF_NUMBER_ICON] is off. */
@SuppressLint("ViewConstructor")
class InkPageNumber(context: Context, @DrawableRes private val actionIcon: Int, description: String, onClick: () -> Unit) : InkButton(context) {
    private val keepsIcon = context.inkPrefs().getBoolean(InkPagedList.PREF_NUMBER_ICON, true)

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

    /** Without a page number in it the button would be empty and its action could not be found, so the icon stays then. */
    fun show(number: CharSequence) {
        if (text.toString() != number.toString()) text = number
        val shownIcon = if (keepsIcon || number.isEmpty()) actionIcon else 0
        if (icon != shownIcon) icon = shownIcon
    }

    private companion object {
        const val ICON_DP = 16f
        const val PADDING_DP = 6f
        const val SIDE_PADDING_DP = 16f
    }
}
