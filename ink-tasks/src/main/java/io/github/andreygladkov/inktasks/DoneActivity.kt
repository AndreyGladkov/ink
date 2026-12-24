package io.github.andreygladkov.inktasks

import android.content.Context
import android.content.Intent
import android.view.View
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inktasks.store.TaskLists
import io.github.andreygladkov.inktasks.task.TaskActivity
import io.github.andreygladkov.inktasks.tasks.Task
import io.github.andreygladkov.inktasks.ui.DueLabels
import io.github.andreygladkov.inktasks.ui.MarkPause
import io.github.andreygladkov.inktasks.ui.TaskRows

class DoneActivity : InkPagedActivity() {
    private val lists get() = TaskLists.of(this)
    private val list get() = intent.getStringExtra(EXTRA_LIST).orEmpty()
    private val pause = MarkPause(::rebuild)

    private val deleteAction by lazy {
        InkActionMenu(this).apply {
            actions = listOf(InkAction(R.drawable.ic_delete, getString(R.string.delete_done), getString(R.string.delete_done_confirm)) {
                lists.change(list) { it.deleteDone() }
                rebuild()
            })
        }
    }

    override fun startAction(): View = InkHeader.back(this, ::finish)

    override fun endAction(): View = deleteAction

    override fun outsideState(): Any = lists.read(list).toText()

    override fun InkPagedItems.build() {
        val activity = this@DoneActivity
        val labels = DueLabels(activity, TaskLists.today())
        val done = lists.read(list).tasks.filter { it.isDone }.sortedWith(compareByDescending(nullsFirst()) { it.doneOn })
        deleteAction.visibility = if (done.isEmpty()) View.INVISIBLE else View.VISIBLE
        if (done.isEmpty()) return item { InkTextView(activity).apply { setText(R.string.no_done) } }
        val rows = TaskRows(activity, labels, onCheck = ::uncheck, onOpen = { task ->
            if (!pause.isHolding) startActivity(TaskActivity.edit(activity, list, task.ref))
        })
        done.forEach { task -> item { rows.row(task, detail = task.doneOn?.let { getString(R.string.done_on, labels.dayInSentence(it)) }) } }
    }

    override fun onDestroy() {
        pause.cancel()
        super.onDestroy()
    }

    private fun uncheck(task: Task): Boolean {
        if (pause.isHolding) return false
        lists.change(list) { it.setDone(task.ref, false, TaskLists.today()) }
        pause.hold()
        return true
    }

    companion object {
        private const val EXTRA_LIST = "list"

        fun intent(context: Context, list: String): Intent = Intent(context, DoneActivity::class.java).putExtra(EXTRA_LIST, list)
    }
}
