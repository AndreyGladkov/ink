package io.github.andreygladkov.ink.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.Toast
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkStyle

/**
 * The header while rows are picked for deletion. There is no room for a dialog on e-ink, so the first tap on delete
 * turns the title into the question and the second deletes; [show], called after any other change, takes it back.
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

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(InkStyle.of(context).background)
        addView(InkHeader.button(context, R.drawable.ic_close, context.getString(R.string.picking_cancel)) { onCancel() })
        addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(pickAll)
        addView(delete)
        pickAll.setOnClickListener { if (allPicked) onClearAll() else onPickAll() }
        delete.setOnClickListener {
            if (deleteAsked) onDelete() else {
                deleteAsked = true
                render()
            }
        }
    }

    fun show(picked: Int, allPicked: Boolean) {
        this.picked = picked
        this.allPicked = allPicked
        deleteAsked = false
        render()
    }

    companion object {
        fun reportFailedDeletes(context: Context, failed: Int) {
            if (failed > 0) Toast.makeText(context, context.getString(R.string.picking_delete_failed, failed), Toast.LENGTH_LONG).show()
        }
    }

    private fun render() {
        title.text = context.getString(if (deleteAsked) R.string.picking_delete_question else R.string.picking_count, picked)
        pickAll.icon = if (allPicked) R.drawable.ic_check_box else R.drawable.ic_check_box_blank
        pickAll.contentDescription = context.getString(if (allPicked) R.string.picking_select_none else R.string.picking_select_all)
        delete.isEnabled = picked > 0
    }
}
