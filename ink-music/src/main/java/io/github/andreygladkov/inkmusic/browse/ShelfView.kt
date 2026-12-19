package io.github.andreygladkov.inkmusic.browse

import android.app.Activity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.media3.common.MediaItem
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkButtonRow
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.play.PlayerActivity
import io.github.andreygladkov.inkmusic.play.PlayerLink
import io.github.andreygladkov.inkmusic.play.Queue
import kotlin.math.roundToInt

class ShelfView(private val activity: Activity, private val link: PlayerLink, @StringRes empty: Int, actionsInHeader: Boolean = false) {
    private val entries = EntryList(activity, empty)
    private var queue: () -> List<MediaItem> = { emptyList() }
    private val actions: List<View> = if (actionsInHeader) {
        listOf(
            InkHeader.button(activity, R.drawable.ic_shuffle, activity.getString(R.string.shuffle)) { startQueue(shuffle = true) },
            InkHeader.button(activity, R.drawable.ic_play, activity.getString(R.string.play)) { startQueue(shuffle = false) },
        )
    } else {
        listOf(InkButtonRow(activity, dp(GAP_DP), 1f).apply {
            val padding = dp(GAP_DP)
            setPadding(padding, padding / 2, padding, padding / 2)
            addButton(button(R.string.play, R.drawable.ic_play) { startQueue(shuffle = false) })
            addButton(button(R.string.shuffle, R.drawable.ic_shuffle) { startQueue(shuffle = true) })
        })
    }
    val headerActions: List<View> = actions.takeIf { actionsInHeader }.orEmpty()
    val pages get() = entries.list

    val view: View = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        if (!actionsInHeader) addView(actions.single(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(entries.view, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
    }

    fun show(shelf: Shelf, context: Shelf.Context) {
        actions.forEach { it.visibility = if (shelf.tracks.isEmpty()) View.GONE else View.VISIBLE }
        queue = { Queue.items(context.tree, context.catalog, shelf.tracks) }
        entries.show(shelf.entries)
    }

    private fun startQueue(shuffle: Boolean) {
        val player = link.player ?: return
        Queue.play(activity, player, queue(), 0, shuffle)
        activity.startActivity(PlayerActivity.intent(activity))
    }

    private fun button(@StringRes label: Int, @DrawableRes icon: Int, onClick: () -> Unit) = InkButton(activity).apply {
        setText(label)
        this.icon = icon
        iconPosition = InkButton.IconPosition.START
        textScale = InkStyle.SECONDARY_SCALE
        paddingDp = COMPACT_PADDING_DP
        minHeight = dp(COMPACT_HEIGHT_DP)
        setOnClickListener { onClick() }
    }

    private fun dp(value: Float) = (value * activity.resources.displayMetrics.density).roundToInt()

    private companion object {
        const val GAP_DP = 8f
        const val COMPACT_PADDING_DP = 6f
        const val COMPACT_HEIGHT_DP = 40f
    }
}
