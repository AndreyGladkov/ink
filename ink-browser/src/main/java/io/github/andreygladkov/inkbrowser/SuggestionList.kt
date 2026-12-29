package io.github.andreygladkov.inkbrowser

import android.annotation.SuppressLint
import android.content.Context
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.DottedDrawable
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.inkbrowser.places.PageNameView
import io.github.andreygladkov.inkbrowser.places.Place
import kotlin.math.roundToInt

/** Known pages over the bottom of the page, which keeps its height; drawn anew only when they are others. */
@SuppressLint("ViewConstructor")
class SuggestionList(context: Context, private val onChosen: (String) -> Unit) : LinearLayout(context) {
    private var shown = emptyList<Place>()
    private val rows = LinearLayout(context).apply {
        orientation = VERTICAL
        dividerDrawable = DottedDrawable(context)
        showDividers = SHOW_DIVIDER_MIDDLE
    }
    private val sidePx = (SIDE_DP * resources.displayMetrics.density).roundToInt()

    init {
        orientation = VERTICAL
        isClickable = true
        isVisible = false
        setBackgroundColor(InkStyle.of(context).background)
        addView(InkHeader.line(context))
        addView(rows, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun show(places: List<Place>) {
        if (places == shown) return
        shown = places
        rows.removeAllViews()
        isVisible = places.isNotEmpty()
        places.forEach { place ->
            rows.addView(PageNameView(context, place.title.ifBlank { place.url }, place.url).apply {
                setPadding(sidePx, paddingTop, sidePx, paddingBottom)
                setOnClickListener { onChosen(place.url) }
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
    }

    private companion object {
        const val SIDE_DP = 16f
    }
}
