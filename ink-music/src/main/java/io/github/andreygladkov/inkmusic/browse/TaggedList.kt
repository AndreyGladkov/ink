package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.library.TagIndex
import io.github.andreygladkov.ink.ui.InkTextView
import kotlin.math.roundToInt

/**
 * A list built from the tags, with how far their reading has got above it. While tags are read the list is filled
 * once and then left alone until the end, since every redraw costs the e-ink panel a refresh.
 */
class TaggedList(private val activity: Activity, @StringRes empty: Int) {
    private val entries = EntryList(activity, empty)
    val pages get() = entries.list
    private var isFilled = false
    private val progress = InkTextView(activity).apply {
        textScale = InkStyle.SECONDARY_SCALE
        val padding = (PADDING_DP * activity.resources.displayMetrics.density).roundToInt()
        setPadding(padding * 2, padding, padding * 2, padding)
    }

    val view: View = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        addView(progress)
        addView(entries.view, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
    }

    fun show(list: () -> List<EntryList.Entry>) {
        val reading = TagIndex.music.progress
        progress.text = reading?.let { activity.getString(R.string.reading_tags, it.done, it.total) }.orEmpty()
        progress.visibility = if (reading == null) View.GONE else View.VISIBLE
        if (reading != null && isFilled) return
        isFilled = true
        entries.show(list(), showsEmpty = reading == null)
    }

    private companion object {
        const val PADDING_DP = 8f
    }
}
