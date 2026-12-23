package io.github.andreygladkov.inkcalendar.event

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.confirmBeforeAction
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkcalendar.R
import io.github.andreygladkov.inkcalendar.events.CalendarClock
import io.github.andreygladkov.inkcalendar.events.EventFormat
import io.github.andreygladkov.inkcalendar.events.EventStore
import io.github.andreygladkov.inkcalendar.events.EventWriter
import io.github.andreygladkov.inkcalendar.events.Occurrence
import io.github.andreygladkov.inkcalendar.events.Repeat
import kotlin.math.roundToInt

class EventActivity : InkPagedActivity() {
    private data class Shown(val occurrence: Occurrence?, val reminders: List<Int>)

    private enum class Change { EDIT, DELETE }

    private val eventId get() = intent.getLongExtra(EXTRA_EVENT, -1)
    private val begin get() = intent.getLongExtra(EXTRA_BEGIN, 0)

    /** A change to a repeating event waits for the choice between its occurrence and the whole series. */
    private var asked: Change? = null
    private var repeats = false
    private val editButton by lazy {
        iconButton(this, R.drawable.ic_edit, getString(R.string.edit_event)).apply {
            setOnClickListener { if (repeats) ask(Change.EDIT) else edit(onlyThis = false) }
        }
    }

    override fun startAction(): View = editButton

    override fun outsideState(): Any = load()

    override fun InkPagedItems.build() {
        spreads = false
        val (occurrence, reminders) = load()
        editButton.visibility = if (occurrence?.editable == true) View.VISIBLE else View.GONE
        if (occurrence == null) return item { text(getString(R.string.event_gone)) }
        repeats = occurrence.repeats
        if (asked == Change.EDIT) {
            section(getString(R.string.edit_event))
            scope { onlyThis -> edit(onlyThis) }
        }
        val format = EventFormat(this@EventActivity)
        item {
            text(occurrence.title.ifBlank { getString(R.string.no_title) }).apply {
                textScale = InkStyle.TITLE_SCALE
                isBold = true
                if (asked == Change.EDIT) setPadding(0, dp(ACTION_GAP_DP), 0, 0)
            }
        }
        format.span(occurrence).forEach { line -> item { text(line) } }
        occurrence.rule?.let { rule -> item { text(getString(Repeat.of(rule)?.label ?: R.string.event_repeats)) } }
        section(getString(R.string.event_calendar))
        item { text(occurrence.calendarName) }
        if (occurrence.location.isNotBlank()) {
            section(getString(R.string.event_location))
            item { text(occurrence.location) }
        }
        if (occurrence.notes.isNotBlank()) {
            section(getString(R.string.event_notes))
            longText(occurrence.notes)
        }
        if (reminders.isNotEmpty()) {
            section(getString(R.string.event_reminders))
            reminders.forEach { minutes -> item { text(format.reminder(minutes)) } }
        }
        if (!occurrence.editable) return
        if (!occurrence.repeats) {
            item {
                deleteButton {}.apply {
                    confirmBeforeAction(R.string.delete_confirm) { if (occurrence.originalId != null) cancel() else delete() }
                }
            }
            return
        }
        item { deleteButton { ask(Change.DELETE) } }
        if (asked == Change.DELETE) scope { onlyThis -> if (onlyThis) deleteOccurrence() else delete() }
    }

    private fun InkPagedItems.scope(action: (onlyThis: Boolean) -> Unit) {
        item { InkSettings.rowButton(this@EventActivity, getString(R.string.only_this_event)) { action(true) } }
        item { InkSettings.rowButton(this@EventActivity, getString(R.string.whole_series)) { action(false) } }
    }

    private fun deleteButton(onClick: () -> Unit) = InkSettings.rowButton(this, getString(R.string.delete_event), onClick).apply {
        (layoutParams as LinearLayout.LayoutParams).topMargin = dp(ACTION_GAP_DP)
    }

    /** The choice for ✎ is put on top, where the page row's button can show it, wherever the event was turned to. */
    private fun ask(change: Change) {
        asked = if (asked == change) null else change
        if (change == Change.EDIT) rebuildFromTop() else rebuild()
    }

    @Suppress("DEPRECATION")
    private fun edit(onlyThis: Boolean) {
        asked = null
        startActivityForResult(EditActivity.edit(this, eventId, begin, onlyThis), REQUEST_EDIT)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_EDIT) return
        EditActivity.savedEvent(data)?.let { intent.putExtra(EXTRA_EVENT, it) }
        EditActivity.savedBegin(data)?.let { intent.putExtra(EXTRA_BEGIN, it) }
    }

    private fun delete() {
        EventWriter.of(this).delete(eventId)
        finish()
    }

    private fun cancel() {
        EventWriter.of(this).cancel(eventId)
        finish()
    }

    private fun deleteOccurrence() {
        EventWriter.of(this).deleteOccurrence(eventId, begin)
        finish()
    }

    private fun load(): Shown {
        val store = EventStore(contentResolver, emptySet())
        val occurrence = store.occurrence(eventId, begin, CalendarClock.zone)
        return Shown(occurrence, if (occurrence == null) emptyList() else store.reminders(eventId))
    }

    private fun text(value: String) = InkTextView(this).apply { text = value }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val EXTRA_EVENT = "event"
        private const val EXTRA_BEGIN = "begin"
        private const val REQUEST_EDIT = 1
        private const val ACTION_GAP_DP = 20f

        fun intent(context: Context, eventId: Long, begin: Long): Intent =
            Intent(context, EventActivity::class.java).putExtra(EXTRA_EVENT, eventId).putExtra(EXTRA_BEGIN, begin)
    }
}
