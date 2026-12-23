package io.github.andreygladkov.inktasks.ui

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.IconSpan
import io.github.andreygladkov.ink.ui.InkTitledButton
import io.github.andreygladkov.inktasks.R
import io.github.andreygladkov.inktasks.tasks.Task
import kotlin.math.roundToInt

class TaskRows(
    private val context: Context,
    private val labels: DueLabels,
    private val onCheck: (Task) -> Boolean,
    private val onOpen: (Task) -> Unit,
) {
    private val style = InkStyle.of(context)

    fun row(task: Task, isSubtask: Boolean = false, isFramed: Boolean = false, detail: String? = null): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(if (isSubtask) SUBTASK_INDENT_DP else 0f), 0, dp(if (isFramed) FRAME_MARGIN_DP else 0f), 0)
        addView(box(task, isSubtask))
        addView(InkTitledButton(context, task.title, MAX_TITLE_LINES) { title, oneLine -> text(task, title, detail, oneLine) }.apply {
            isBordered = isFramed
            setOnClickListener { onOpen(task) }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }

    /** [onCheck] answers whether the tap was taken, so the box shows its new state only then. */
    private fun box(task: Task, isSubtask: Boolean) = TaskBox(context).apply {
        if (isSubtask) iconSizeDp = SUBTASK_BOX_DP
        show(task.title, task.isDone)
        setOnClickListener { if (onCheck(task)) show(task.title, !task.isDone) }
    }

    /** Overdue is the one thing that must stand out on a page of tasks, so its date is drawn white on black. */
    private fun text(task: Task, title: String, detail: String?, oneLine: (String) -> String): CharSequence {
        val text = SpannableStringBuilder(title)
        val note = task.notes.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
        val due = task.due?.takeIf { !task.isDone }
        val repeats = task.repeats && !task.isDone
        val small = listOfNotNull(note, detail).map(oneLine)
        if (small.isEmpty() && due == null && !repeats) return text
        text.append('\n')
        val start = text.length
        text.append(small.joinToString("\n"))
        if (small.isNotEmpty() && (due != null || repeats)) text.append('\n')
        if (due != null) {
            val overdue = labels.isOverdue(due)
            val from = text.length
            val day = task.reminder?.takeIf { it.toLocalDate() == due }?.let { "${labels.day(due)}, ${labels.time(it.toLocalTime())}" } ?: labels.day(due)
            text.append(if (overdue) " $day " else day)
            if (overdue) {
                text.setSpan(BackgroundColorSpan(style.foreground), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                text.setSpan(ForegroundColorSpan(style.background), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (repeats) text.append(' ')
        }
        if (repeats) {
            val from = text.length
            text.append(REPEAT_MARK)
            text.setSpan(IconSpan(context, R.drawable.ic_repeat), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        text.setSpan(RelativeSizeSpan(InkStyle.SECONDARY_SCALE), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text
    }

    private fun dp(value: Float) = (value * context.resources.displayMetrics.density).roundToInt()

    private companion object {
        const val SUBTASK_BOX_DP = 24f
        const val SUBTASK_INDENT_DP = 40f
        const val FRAME_MARGIN_DP = 12f
        const val MAX_TITLE_LINES = 2
        const val REPEAT_MARK = "🔁"
    }
}
