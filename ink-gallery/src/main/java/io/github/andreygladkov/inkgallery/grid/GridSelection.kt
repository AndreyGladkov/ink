package io.github.andreygladkov.inkgallery.grid

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isInvisible
import io.github.andreygladkov.ink.ui.BackToStart
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkgallery.R
import io.github.andreygladkov.inkgallery.media.MediaAccess
import io.github.andreygladkov.inkgallery.viewer.Actions
import kotlin.math.roundToInt

/**
 * Picking items of [grid]: how many are picked in place of [covered], and in the grid's page row Share at the start,
 * Delete and Cancel at the end. Back cancels too, and a deletion the system confirms ends the picking and calls
 * [onDeleted]. What is covered keeps its room, so the grid keeps its size and its pages do not shift when picking starts.
 */
class GridSelection(
    private val activity: Activity,
    private val grid: PhotoGrid,
    private val covered: View,
    private val onDeleted: () -> Unit,
) {
    private val title = InkHeader.title(activity, "").apply { fittedScale = 1f }
    private val back = BackToStart(activity) { grid.clearSelection() }
    private val titleBar: View = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        val side = (TITLE_PADDING_DP * resources.displayMetrics.density).roundToInt()
        setPadding(side, 0, side, 0)
        addView(title)
        isInvisible = true
    }
    private val share = iconButton(activity, R.drawable.ic_share, activity.getString(R.string.share)).apply {
        setOnClickListener { Actions.share(activity, grid.selection) }
    }
    private val menu = InkActionMenu(activity)

    val view: View = FrameLayout(activity).apply {
        addView(covered, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(titleBar, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    init {
        listOf(share, menu).forEach { it.isInvisible = true }
        grid.view.addFooterView(share, atStart = true)
        grid.view.addFooterView(menu)
        grid.onSelectionChanged = ::show
    }

    /** The "manage media" right may have been given or taken in the settings while the picking went on. */
    fun onResume() {
        menu.actions = actions()
    }

    /** True when the press only ended the picking. */
    fun onBackPressed() = back.onBackPressed()

    /** True when [requestCode] was the picked items' deletion. */
    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != Actions.REQUEST_DELETE) return false
        if (resultCode == Activity.RESULT_OK) {
            grid.clearSelection()
            onDeleted()
        }
        return true
    }

    private fun show() {
        val picking = grid.isSelecting
        back.isAway = picking
        covered.isInvisible = picking
        listOf(titleBar, share, menu).forEach { it.isInvisible = !picking }
        title.text = activity.getString(R.string.selected_count, grid.selection.size)
        menu.actions = actions()
    }

    /** The system asks before a deletion in its own dialog, unless the "manage media" right takes that dialog away. */
    private fun actions() = listOf(
        InkAction(R.drawable.ic_delete, activity.getString(R.string.delete), activity.getString(R.string.delete_confirm).takeIf { MediaAccess.canManage(activity) }) {
            Actions.askToDelete(activity, grid.selection)
        },
        InkAction(R.drawable.ic_close, activity.getString(R.string.cancel)) { grid.clearSelection() },
    )

    private companion object {
        const val TITLE_PADDING_DP = 16f
    }
}
