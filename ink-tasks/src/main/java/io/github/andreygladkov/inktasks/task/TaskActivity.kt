package io.github.andreygladkov.inktasks.task

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkScrollPager
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.InlinePickers
import io.github.andreygladkov.ink.ui.PermissionGate
import io.github.andreygladkov.ink.ui.addSection
import io.github.andreygladkov.ink.ui.confirmBeforeAction
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.ink.ui.valueRow
import io.github.andreygladkov.inktasks.MainActivity
import io.github.andreygladkov.inktasks.R
import io.github.andreygladkov.inktasks.remind.ReminderNotifications
import io.github.andreygladkov.inktasks.store.TaskLists
import io.github.andreygladkov.inktasks.tasks.Task
import io.github.andreygladkov.inktasks.tasks.TaskFile
import io.github.andreygladkov.inktasks.tasks.TaskRef
import io.github.andreygladkov.inktasks.ui.DueLabels
import io.github.andreygladkov.inktasks.ui.TaskRows
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

/**
 * Each field is written to the file when it is left, so nothing is lost on Back, and Cancel writes back the fields the
 * task had when the screen opened; what a button did, such as marking it done or adding a subtask, stays done.
 */
class TaskActivity : Activity() {
    private val lists get() = TaskLists.of(this)
    private lateinit var list: String
    private var ref: TaskRef? = null
    private var parent: TaskRef? = null
    private var task: Task? = null
    private var opened: Opened? = null
    private var newDue: LocalDate? = null
    private var newTime: LocalTime? = null
    private var newRepeat: String? = null
    private var isClosed = false
    private lateinit var labels: DueLabels
    private lateinit var titleField: InkEditText
    private lateinit var notesField: InkEditText
    private lateinit var dueLabel: InkTextView
    private lateinit var dueButton: InkButton
    private lateinit var removeDueButton: InkButton
    private lateinit var repeatLabel: InkTextView
    private lateinit var repeatButton: InkButton
    private lateinit var removeRepeatButton: InkButton
    private lateinit var reminderSection: View
    private lateinit var reminderLabel: InkTextView
    private lateinit var timeButton: InkButton
    private lateinit var removeReminderButton: InkButton
    private lateinit var notificationsOff: View
    private lateinit var allowNotifications: InkButton
    private val notificationGate by lazy { PermissionGate(this, Manifest.permission.POST_NOTIFICATIONS, REQUEST_NOTIFICATIONS) }
    private lateinit var subtasks: LinearLayout
    private lateinit var subtaskSection: View
    private lateinit var doneButton: InkButton
    private lateinit var moveButton: InkButton
    private lateinit var deleteButton: InkButton
    private lateinit var pickers: InlinePickers

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = intent.getStringExtra(EXTRA_LIST) ?: return finish()
        ref = refOf(intent, EXTRA_LINE, EXTRA_OCCURRENCE)
        parent = refOf(intent, EXTRA_PARENT_LINE, EXTRA_PARENT_OCCURRENCE)
        labels = DueLabels(this, TaskLists.today())
        opened = savedInstanceState?.let(Opened::from) ?: ref?.let { lists.read(list).find(it) }?.let(::Opened)
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(body())
        }
        val pager = InkScrollPager(this, scroll).apply {
            addStart(InkHeader.save(this@TaskActivity, ::finish))
            addEnd(InkHeader.cancel(this@TaskActivity, ::cancel))
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@TaskActivity, getString(headerTitle()), null))
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(pager, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }, underKeyboard = pager)
        if (ref == null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            titleField.requestFocus()
        }
        pickers.restore(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pickers.save(outState)
        opened?.save(outState)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing && !isClosed) pickers.take()
        saveFields()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_NOTIFICATIONS) show()
    }

    private fun headerTitle() = when {
        ref != null -> R.string.task
        parent != null -> R.string.new_subtask
        else -> R.string.new_task
    }

    private fun body() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = dp(PADDING_DP)
        setPadding(padding, padding, padding, padding)
        pickers = InlinePickers(this@TaskActivity, dp(GAP_DP))
        titleField = InkEditText(this@TaskActivity).apply {
            isBordered = true
            hint = getString(R.string.title_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setOnFocusChangeListener { _, focused -> if (!focused) saveFields() }
            setOnEditorActionListener { _, _, _ ->
                saveFields()
                false
            }
        }
        addView(titleField, wide())
        addSection(getString(R.string.notes))
        notesField = InkEditText(this@TaskActivity).apply {
            isBordered = true
            isSingleLine = false
            hint = getString(R.string.notes_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            minLines = NOTES_MIN_LINES
            gravity = Gravity.TOP or Gravity.START
            setOnFocusChangeListener { _, focused -> if (!focused) saveFields() }
        }
        addView(notesField, wide().apply { topMargin = dp(GAP_DP) })
        addSection(getString(R.string.due))
        dueLabel = InkTextView(this@TaskActivity)
        dueButton = iconButton(this@TaskActivity, R.drawable.ic_edit, getString(R.string.set_due))
        removeDueButton = iconButton(this@TaskActivity, R.drawable.ic_delete, getString(R.string.remove_due)).apply { setOnClickListener { setDue(null) } }
        addView(valueRow(this@TaskActivity, dueLabel, dueButton, removeDueButton), wide())
        addView(pickers.date(DUE, dueButton, { task?.due ?: newDue.takeIf { task == null } }, TaskLists::today, ::setDue), wide())
        addSection(getString(R.string.repeat))
        repeatLabel = InkTextView(this@TaskActivity)
        repeatButton = iconButton(this@TaskActivity, R.drawable.ic_edit, getString(R.string.set_repeat))
        removeRepeatButton = iconButton(this@TaskActivity, R.drawable.ic_delete, getString(R.string.remove_repeat)).apply { setOnClickListener { setRepeat(null) } }
        addView(valueRow(this@TaskActivity, repeatLabel, repeatButton, removeRepeatButton), wide())
        val repeats = RepeatChoice.entries.map { it to getString(it.button) }
        addView(pickers.options(REPEAT, repeatButton, repeats, REPEAT_BUTTONS_PER_ROW, { RepeatChoice.of(shownRepeat()) }) { setRepeat(it.rule) }, wide())
        reminderSection = reminderSection()
        addView(reminderSection, wide())
        subtaskSection = LinearLayout(this@TaskActivity).apply {
            orientation = LinearLayout.VERTICAL
            addSection(getString(R.string.subtasks))
            subtasks = LinearLayout(this@TaskActivity).apply { orientation = LinearLayout.VERTICAL }
            addView(subtasks, wide())
            addView(action(R.string.add_subtask, R.drawable.ic_add) { addSubtask() }, wide().apply { topMargin = dp(GAP_DP) })
        }
        addView(subtaskSection, wide())
        doneButton = action(R.string.mark_done, R.drawable.ic_check_box) { toggleDone() }
        addView(doneButton, wide().apply { topMargin = dp(SECTION_GAP_DP) })
        moveButton = action(R.string.move, 0) { move() }
        addView(moveButton, wide().apply { topMargin = dp(GAP_DP) })
        deleteButton = action(R.string.delete, R.drawable.ic_delete) {}.apply { confirmBeforeAction(R.string.delete_confirm) { delete() } }
        addView(deleteButton, wide().apply { topMargin = dp(GAP_DP) })
    }

    private fun reminderSection() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addSection(getString(R.string.reminder))
        reminderLabel = InkTextView(this@TaskActivity)
        timeButton = iconButton(this@TaskActivity, R.drawable.ic_edit, getString(R.string.set_time))
        val timeSlot = pickers.time(REMINDER, timeButton, { (task?.reminder ?: newReminder().takeIf { task == null })?.toLocalTime() ?: newTime ?: DEFAULT_REMINDER },
            ::setReminderTime)
        removeReminderButton = iconButton(this@TaskActivity, R.drawable.ic_delete, getString(R.string.remove_reminder)).apply {
            setOnClickListener { removeReminder() }
        }
        addView(valueRow(this@TaskActivity, reminderLabel, timeButton, removeReminderButton), wide())
        addView(timeSlot, wide())
        allowNotifications = InkButton(this@TaskActivity)
        notificationsOff = LinearLayout(this@TaskActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkTextView(this@TaskActivity).apply {
                setText(R.string.notifications_off)
                textScale = InkStyle.SECONDARY_SCALE
                setPadding(0, dp(GAP_DP), 0, dp(GAP_DP))
            }, wide())
            addView(allowNotifications, wide())
        }
        addView(notificationsOff, wide())
    }

    private fun action(label: Int, icon: Int, onClick: () -> Unit) = InkButton(this).apply {
        setText(label)
        this.icon = icon
        iconPosition = InkButton.IconPosition.START
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setOnClickListener { onClick() }
    }

    private fun reload() {
        if (isClosed) return
        val current = ref
        if (current != null) {
            task = lists.read(list).find(current) ?: return close()
        }
        show()
    }

    private fun show() {
        val task = task
        if (task != null) {
            if (titleField.text.toString().trim() != task.title) titleField.setText(task.title)
            if (notesField.text.toString().trimEnd() != task.notes) notesField.setText(task.notes)
        }
        val due = task?.due ?: newDue.takeIf { task == null }
        dueLabel.text = due?.let(labels::withDate) ?: getString(R.string.no_due)
        dueButton.contentDescription = getString(if (due == null) R.string.set_due else R.string.change_due)
        removeDueButton.visibility = if (due != null) View.VISIBLE else View.GONE
        showRepeat(shownRepeat())
        showReminder(due, task?.reminder ?: newReminder().takeIf { task == null })
        val file = lists.read(list)
        val isTop = task == null && parent == null || file.tasks.any { it.ref == ref }
        subtaskSection.visibility = if (isTop) View.VISIBLE else View.GONE
        showSubtasks(task?.subtasks.orEmpty())
        doneButton.visibility = if (task != null) View.VISIBLE else View.GONE
        doneButton.setText(if (task?.isDone == true) R.string.mark_open else R.string.mark_done)
        doneButton.icon = if (task?.isDone == true) R.drawable.ic_check_box_outline else R.drawable.ic_check_box
        moveButton.visibility = if (task != null && canMove(task, file)) View.VISIBLE else View.GONE
        deleteButton.visibility = doneButton.visibility
    }

    private fun showRepeat(rule: String?) {
        val choice = RepeatChoice.of(rule)
        repeatLabel.text = choice?.let { getString(it.label) } ?: rule ?: getString(R.string.no_repeat)
        repeatButton.contentDescription = getString(if (rule == null) R.string.set_repeat else R.string.change_repeat)
        removeRepeatButton.visibility = if (rule != null) View.VISIBLE else View.GONE
    }

    private fun showReminder(due: LocalDate?, reminder: LocalDateTime?) {
        reminderSection.visibility = if (due != null || reminder != null) View.VISIBLE else View.GONE
        reminderLabel.text = reminder?.let { labels.reminder(it, due) } ?: getString(R.string.no_reminder)
        timeButton.contentDescription = getString(if (reminder == null) R.string.set_time else R.string.change_time)
        removeReminderButton.visibility = if (reminder != null) View.VISIBLE else View.GONE
        val notifying = ReminderNotifications.canShow(this)
        notificationsOff.visibility = if (reminder != null && !notifying) View.VISIBLE else View.GONE
        if (notifying) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationGate.isGranted) {
            notificationGate.bind(allowNotifications)
        } else {
            allowNotifications.setText(InkR.string.open_settings)
            allowNotifications.setOnClickListener {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
    }

    private fun shownRepeat() = task?.repeat ?: newRepeat.takeIf { task == null }

    private fun newReminder(): LocalDateTime? = newTime?.let { time -> newDue?.atTime(time) }

    private fun canMove(task: Task, file: TaskFile): Boolean {
        val open = file.tasks.filter { !it.isDone }
        return !task.isDone && open.any { it.ref == task.ref } && open.size > 1 && lists.sort(list) == TaskLists.Sort.MANUAL
    }

    private fun showSubtasks(tasks: List<Task>) {
        subtasks.removeAllViews()
        val rows = TaskRows(this, labels, onCheck = { sub ->
            saveFields()
            lists.change(list) { it.setDone(sub.ref, !sub.isDone, labels.today) }
            reload()
            true
        }, onOpen = { sub ->
            saveFields()
            startActivity(edit(this, list, sub.ref))
        })
        tasks.forEach { subtasks.addView(rows.row(it), wide()) }
    }

    private fun saveFields() {
        if (isClosed) return
        val title = titleField.text.toString().trim()
        val notes = notesField.text.toString().trimEnd()
        val current = ref
        if (current == null) {
            if (title.isEmpty()) return
            val parent = parent
            val reminder = newReminder()
            apply { file -> if (parent != null) file.addSubtask(parent, title, newDue, notes, reminder, newRepeat) else file.add(title, newDue, notes, reminder, newRepeat) }
            return
        }
        val shown = task ?: return
        if (title.isNotEmpty() && title != shown.title) apply { it.setTitle(current, title) }
        val now = ref ?: return
        if (notes != shown.notes) apply { it.setNotes(now, notes) }
    }

    private fun apply(change: (TaskFile) -> TaskFile.Change?) {
        val changed = lists.change(list, change) ?: return close()
        ref = changed.ref
        task = changed.ref?.let(changed.file::find)
    }

    /** A repeat counts from the due date, else the scheduled or start date, so a task left without any loses its repeat. */
    private fun setDue(date: LocalDate?) {
        settlePickers()
        saveFields()
        val current = ref
        if (current == null) {
            newDue = date
            if (date == null) {
                newTime = null
                newRepeat = null
            }
        } else {
            apply { it.setDue(current, date) }
            val now = ref
            if (date == null && now != null && task?.repeat != null && task?.repeatsFrom == null) apply { it.setRepeat(now, null) }
        }
        show()
    }

    /** A repeat counts from the due date, else the scheduled or start date, so a task without any gets due on its reminder's day, else today. */
    private fun setRepeat(rule: String?) {
        settlePickers()
        saveFields()
        val current = ref
        if (current == null) {
            newRepeat = rule
            if (rule != null && newDue == null) newDue = labels.today
        } else {
            if (rule != null && task?.repeatsFrom == null) apply { it.setDue(current, task?.reminder?.toLocalDate() ?: labels.today) }
            val now = ref ?: return show()
            apply { it.setRepeat(now, rule) }
        }
        show()
    }

    private fun setReminderTime(time: LocalTime) {
        saveFields()
        val current = ref
        if (current == null) {
            newTime = time
        } else {
            val day = task?.reminder?.toLocalDate() ?: task?.due ?: return show()
            apply { it.setReminder(current, day.atTime(time)) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isFinishing) notificationGate.request()
        show()
    }

    private fun removeReminder() {
        settlePickers()
        saveFields()
        val current = ref
        if (current == null) newTime = null else apply { it.setReminder(current, null) }
        show()
    }

    private fun addSubtask() {
        settlePickers()
        saveFields()
        val current = ref ?: return run { titleField.requestFocus() }
        startActivity(createSubtask(this, list, current))
    }

    private fun toggleDone() {
        settlePickers()
        saveFields()
        val current = ref ?: return
        val done = task?.isDone != true
        val wasTop = lists.read(list).tasks.any { it.ref == current }
        apply { it.setDone(current, done, labels.today) }
        if (done && wasTop) close() else show()
    }

    private fun move() {
        settlePickers()
        saveFields()
        val current = ref ?: return
        startActivity(MainActivity.move(this, current))
        close()
    }

    private fun delete() {
        pickers.close()
        val current = ref ?: return close()
        lists.change(list) { it.delete(current) }
        close()
    }

    /** Another change takes the date or time being chosen; a time that does not exist is dropped. */
    private fun settlePickers() {
        if (!pickers.take()) pickers.close()
    }

    private fun cancel() {
        pickers.close()
        isClosed = true
        val current = ref
        val opened = opened
        if (current != null) lists.change(list) { file -> if (opened == null) file.delete(current) else opened.restore(file, current) }
        finish()
    }

    private fun close() {
        isClosed = true
        finish()
    }

    private fun wide() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    private data class Opened(val title: String, val notes: String, val due: LocalDate?, val reminder: LocalDateTime?, val repeat: String?) {
        constructor(task: Task) : this(task.title, task.notes, task.due, task.reminder, task.repeat)

        /** A new due date carries a reminder on the old one along, so the reminder is set again after the date. */
        fun restore(file: TaskFile, ref: TaskRef): TaskFile.Change? {
            val now = file.find(ref)?.let(::Opened) ?: return null
            val steps = buildList<TaskFile.(TaskRef) -> TaskFile.Change?> {
                if (now.title != title) add { setTitle(it, title) }
                if (now.notes != notes) add { setNotes(it, notes) }
                if (now.due != due) add { setDue(it, due) }
                if (now.reminder != reminder || now.due != due) add { setReminder(it, reminder) }
                if (now.repeat != repeat) add { setRepeat(it, repeat) }
            }
            if (steps.isEmpty()) return null
            return steps.fold(TaskFile.Change(file, ref)) { change, step -> change.ref?.let { change.file.step(it) } ?: change }
        }

        fun save(state: Bundle) {
            state.putString(OPENED_TITLE, title)
            state.putString(OPENED_NOTES, notes)
            state.putString(OPENED_DUE, due?.toString())
            state.putString(OPENED_REMINDER, reminder?.toString())
            state.putString(OPENED_REPEAT, repeat)
        }

        companion object {
            fun from(state: Bundle): Opened? = Opened(
                state.getString(OPENED_TITLE) ?: return null,
                state.getString(OPENED_NOTES).orEmpty(),
                state.getString(OPENED_DUE)?.let(LocalDate::parse),
                state.getString(OPENED_REMINDER)?.let(LocalDateTime::parse),
                state.getString(OPENED_REPEAT),
            )
        }
    }

    companion object {
        private const val OPENED_TITLE = "opened_title"
        private const val OPENED_NOTES = "opened_notes"
        private const val OPENED_DUE = "opened_due"
        private const val OPENED_REMINDER = "opened_reminder"
        private const val OPENED_REPEAT = "opened_repeat"
        private const val EXTRA_LIST = "list"
        private const val EXTRA_LINE = "line"
        private const val EXTRA_OCCURRENCE = "occurrence"
        private const val EXTRA_PARENT_LINE = "parent_line"
        private const val EXTRA_PARENT_OCCURRENCE = "parent_occurrence"
        private const val DUE = "due"
        private const val REMINDER = "reminder"
        private const val REPEAT = "repeat"
        private val DEFAULT_REMINDER = LocalTime.of(9, 0)
        private const val REQUEST_NOTIFICATIONS = 3
        private const val PADDING_DP = 16f
        private const val GAP_DP = 8f
        private const val SECTION_GAP_DP = 24f
        private const val REPEAT_BUTTONS_PER_ROW = 3
        private const val NOTES_MIN_LINES = 3

        fun create(context: Context, list: String): Intent = Intent(context, TaskActivity::class.java).putExtra(EXTRA_LIST, list)

        fun edit(context: Context, list: String, ref: TaskRef): Intent =
            create(context, list).putExtra(EXTRA_LINE, ref.line).putExtra(EXTRA_OCCURRENCE, ref.occurrence)

        fun createSubtask(context: Context, list: String, parent: TaskRef): Intent =
            create(context, list).putExtra(EXTRA_PARENT_LINE, parent.line).putExtra(EXTRA_PARENT_OCCURRENCE, parent.occurrence)

        private fun refOf(intent: Intent, line: String, occurrence: String): TaskRef? =
            intent.getStringExtra(line)?.let { TaskRef(it, intent.getIntExtra(occurrence, 0)) }
    }
}
