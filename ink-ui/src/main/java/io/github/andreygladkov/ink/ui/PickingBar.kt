package io.github.andreygladkov.ink.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.view.isGone
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkStyle

/**
 * The row shown while rows are picked for deletion: Delete at its start, as the main action, and Cancel at its end.
 * There is no room for a dialog on e-ink, so the first tap on delete
 * turns it into an inverted «Delete N?» button and the second deletes; [show], called after any other change, takes it
 * back. A changed title alone went unnoticed on the panel, and the first tap read as one that did nothing.
 */
class PickingBar(
    context: Context,
    private val onCancel: () -> Unit,
    private val onPickAll: () -> Unit,
    private val onClearAll: () -> Unit,
    private val onDelete: () -> Unit,
) : LinearLayout(context) {
    private val title = InkHeader.title(context, "")
    private val pickAll = iconButton(context, R.drawable.ic_check_box_blank, context.getString(R.string.picking_select_all))
    private val delete = iconButton(context, R.drawable.ic_delete, context.getString(R.string.picking_delete))
    private var picked = 0
    private var allPicked = false
    private var deleteAsked = false

    /** The view this bar is laid over, hidden while the bar shows so a tap cannot reach it. */
    var covers: View? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(InkStyle.of(context).background)
        addView(delete.apply { iconPosition = InkButton.IconPosition.START })
        addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(pickAll)
        addView(InkHeader.button(context, R.drawable.ic_close, context.getString(R.string.picking_cancel)) { onCancel() })
        pickAll.setOnClickListener { if (allPicked) onClearAll() else onPickAll() }
        delete.setOnClickListener {
            if (deleteAsked) onDelete() else {
                deleteAsked = true
                render()
            }
        }
    }

    /** Another bar may lie over the same view, so one that stays hidden must not bring that view back. */
    override fun setVisibility(visibility: Int) {
        if (visibility == this.visibility) return
        super.setVisibility(visibility)
        covers?.visibility = if (visibility == VISIBLE) INVISIBLE else VISIBLE
    }

    fun show(picked: Int, allPicked: Boolean) {
        this.picked = picked
        this.allPicked = allPicked
        deleteAsked = false
        render()
    }

    companion object {
        /**
         * Lays [bar] over [tabs], whose room it takes while picking: shown above the lists it would shrink them, and
         * each list would be paged again from its first row, carrying the row just picked off its page.
         */
        fun overTabs(tabs: View, bar: PickingBar) = FrameLayout(tabs.context).apply {
            addView(tabs, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(bar, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            bar.covers = tabs
        }

        fun reportFailedDeletes(context: Context, failed: Int) {
            if (failed > 0) Toast.makeText(context, context.getString(R.string.picking_delete_failed, failed), Toast.LENGTH_LONG).show()
        }
    }

    private fun render() {
        title.text = context.getString(R.string.picking_count, picked)
        pickAll.icon = if (allPicked) R.drawable.ic_check_box else R.drawable.ic_check_box_blank
        pickAll.contentDescription = context.getString(if (allPicked) R.string.picking_select_none else R.string.picking_select_all)
        pickAll.isGone = deleteAsked
        delete.text = if (deleteAsked) context.getString(R.string.picking_delete_question, picked) else ""
        delete.isSelected = deleteAsked
        delete.isEnabled = picked > 0
    }
}
