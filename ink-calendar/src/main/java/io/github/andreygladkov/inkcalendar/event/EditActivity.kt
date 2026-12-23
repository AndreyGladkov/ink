package io.github.andreygladkov.inkcalendar.event

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.AutosaveActivity
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkScrollPager
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.InlinePickers
import io.github.andreygladkov.ink.ui.addSection
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.ink.ui.keepsWithPrevious
import io.github.andreygladkov.ink.ui.valueRow
import io.github.andreygladkov.inkcalendar.R
import io.github.andreygladkov.inkcalendar.events.CalendarClock
import io.github.andreygladkov.inkcalendar.events.CalendarInfo
import io.github.andreygladkov.inkcalendar.events.EventDraft
import io.github.andreygladkov.inkcalendar.events.EventFormat
import io.github.andreygladkov.inkcalendar.events.EventStore
import io.github.andreygladkov.inkcalendar.events.EventWriter
import io.github.andreygladkov.inkcalendar.events.Repeat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

class EditActivity : AutosaveActivity() {
    private val zone get() = CalendarClock.zone
    private lateinit var format: EventFormat
    private lateinit var draft: EventDraft
    private var opened: EventDraft? = null
    private var eventId: Long? = null
    private val onlyThis get() = intent.getBooleanExtra(EXTRA_ONLY_THIS, false)
    private var shownReminder: Int? = null
    private lateinit var calendars: List<CalendarInfo>
    private lateinit var titleField: InkEditText
    private lateinit var startLabel: InkTextView
    private lateinit var startTime: InkButton
    private lateinit var endLabel: InkTextView
    private lateinit var endTime: InkButton
    private lateinit var pickers: InlinePickers
    private lateinit var repeatLabel: InkTextView
    private lateinit var repeatButton: InkButton
    private lateinit var removeRepeatButton: InkButton
    private lateinit var calendarLabel: InkTextView
    private lateinit var reminderLabel: InkTextView
    private lateinit var reminderButton: InkButton
    private lateinit var removeReminderButton: InkButton
    private lateinit var error: InkTextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        format = EventFormat(this, zone)
        eventId = intent.getLongExtra(EXTRA_EVENT, -1).takeIf { it >= 0 }
        calendars = writableCalendars()
        draft = savedInstanceState?.let(::restore) ?: start()?.also { opened = it.copy(title = it.title.trim()) } ?: return finish()
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(body())
        }
        val pager = InkScrollPager(this, scroll).apply {
            addStart(InkHeader.save(this@EditActivity, ::leave))
            addEnd(InkHeader.cancel(this@EditActivity) { if (pickers.isOpen) pickers.close() else finish() })
        }
        val header = InkHeader.of(this, getString(title(null)), null)
        pickers.onOpenChanged = { opened -> InkHeader.setTitle(header, getString(title(opened))) }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header)
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(pager, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }, underKeyboard = pager)
        show()
        pickers.restore(savedInstanceState)
    }

    /** An open month or time can take the whole of a small screen, so the header says whose it is. */
    private fun title(picker: String?) = when (picker) {
        START_DATE, START_TIME -> R.string.event_start
        END_DATE, END_TIME -> R.string.event_end
        else -> if (eventId == null) R.string.new_event else R.string.event
    }

    private fun writableCalendars(): List<CalendarInfo> {
        val store = EventStore.of(this)
        store.writableCalendars().takeIf { it.isNotEmpty() }?.let { return it }
        EventWriter.of(this).createLocalCalendar(getString(R.string.local_calendar))
        return store.writableCalendars()
    }

    private fun start(): EventDraft? {
        val id = eventId
        if (id != null) {
            val store = EventStore(contentResolver, emptySet())
            val occurrence = store.occurrence(id, intent.getLongExtra(EXTRA_BEGIN, 0), zone) ?: return null
            shownReminder = store.reminders(id).firstOrNull()
            return EventDraft.of(occurrence, shownReminder, zone)
        }
        val calendar = EventWriter.defaultCalendar(this, calendars) ?: return null
        val date = LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_DATE, CalendarClock.today().toEpochDay()))
        val nextHour = LocalTime.now(CalendarClock.clock).truncatedTo(ChronoUnit.HOURS).plusHours(1)
        val start = date.atTime(nextHour)
        return EventDraft("", allDay = false, start = start, end = start.plusHours(1), calendarId = calendar.id, reminder = null)
    }

    private fun body() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = dp(PADDING_DP)
        setPadding(padding, padding, padding, padding)
        titleField = InkEditText(this@EditActivity).apply {
            isBordered = true
            hint = getString(R.string.title_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setText(draft.title)
        }
        addView(titleField, wide())
        addView(InkSettings.onOff(this@EditActivity, R.string.all_day, draft.allDay) { allDay ->
            if (!pickers.take()) pickers.close()
            draft = draft.copy(allDay = allDay)
            show()
        }, wide())
        pickers = InlinePickers(this@EditActivity, dp(GAP_DP))
        addSection(getString(R.string.event_start))
        startLabel = InkTextView(this@EditActivity)
        val startDate = icon(R.drawable.ic_date, R.string.start_date)
        startTime = icon(R.drawable.ic_time, R.string.start_time)
        addView(valueRow(this@EditActivity, startLabel, startDate, startTime), wide())
        addView(pickers.date(START_DATE, startDate, { draft.start.toLocalDate() }, CalendarClock::today) { chosen(moveStart(draft.start.with(it))) }, wide())
        addView(pickers.time(START_TIME, startTime, { draft.start.toLocalTime() }) { chosen(moveStart(draft.start.with(it))) }, wide())
        addSection(getString(R.string.event_end))
        endLabel = InkTextView(this@EditActivity)
        val endDate = icon(R.drawable.ic_date, R.string.end_date)
        endTime = icon(R.drawable.ic_time, R.string.end_time)
        addView(valueRow(this@EditActivity, endLabel, endDate, endTime), wide())
        addView(pickers.date(END_DATE, endDate, { draft.end.toLocalDate() }, CalendarClock::today) { chosen(draft.copy(end = draft.end.with(it))) }, wide())
        addView(pickers.time(END_TIME, endTime, { draft.end.toLocalTime() }) { chosen(draft.copy(end = draft.end.with(it))) }, wide())
        error = InkTextView(this@EditActivity).apply {
            textScale = InkStyle.SECONDARY_SCALE
            isBold = true
            keepsWithPrevious = true
            visibility = View.GONE
            setPadding(0, dp(GAP_DP) * 2, 0, 0)
        }
        addView(error, wide())
        repeatLabel = InkTextView(this@EditActivity)
        repeatButton = icon(R.drawable.ic_edit, R.string.set_repeat)
        removeRepeatButton = icon(R.drawable.ic_delete, R.string.remove_repeat).apply {
            setOnClickListener {
                if (!pickers.take()) pickers.close()
                chosen(draft.copy(rule = null))
            }
        }
        if (!onlyThis) {
            addSection(getString(R.string.event_repeat))
            addView(valueRow(this@EditActivity, repeatLabel, repeatButton, removeRepeatButton), wide())
            val repeats = Repeat.entries.map { it to getString(it.button) }
            addView(pickers.options(REPEAT, repeatButton, repeats, REPEATS_PER_ROW, { Repeat.of(draft.rule) }) { repeat ->
                if (repeat != Repeat.of(draft.rule)) chosen(draft.copy(rule = repeat.rule))
            }, wide())
        }
        calendarLabel = InkTextView(this@EditActivity)
        if (calendars.size > 1 && eventId == null) {
            addSection(getString(R.string.event_calendar))
            val calendarButton = icon(R.drawable.ic_edit, R.string.choose_calendar)
            addView(valueRow(this@EditActivity, calendarLabel, calendarButton), wide())
            addView(pickers.list(CALENDAR, calendarButton, calendars.map { it.id to it.name }, { draft.calendarId }) { chosen(draft.copy(calendarId = it)) }, wide())
        }
        addSection(getString(R.string.event_reminder))
        reminderLabel = InkTextView(this@EditActivity)
        reminderButton = icon(R.drawable.ic_edit, R.string.set_reminder)
        removeReminderButton = icon(R.drawable.ic_delete, R.string.remove_reminder).apply {
            setOnClickListener {
                if (!pickers.take()) pickers.close()
                chosen(draft.copy(reminder = null))
            }
        }
        addView(valueRow(this@EditActivity, reminderLabel, reminderButton, removeReminderButton), wide())
        val reminders = EventDraft.REMINDERS.filterNotNull().map { it to reminderOption(it) }
        addView(pickers.options(REMINDER, reminderButton, reminders, reminders.size, { draft.reminder }) { chosen(draft.copy(reminder = it)) }, wide())
    }

    private fun icon(drawable: Int, description: Int) = iconButton(this, drawable, getString(description))

    private fun reminderOption(minutes: Int) = getString(when (minutes) {
        0 -> R.string.reminder_short_start
        10 -> R.string.reminder_short_minutes
        60 -> R.string.reminder_short_hour
        else -> R.string.reminder_short_day
    })

    private fun show() {
        startLabel.text = moment(draft.start)
        endLabel.text = moment(draft.end)
        val times = if (draft.allDay) View.GONE else View.VISIBLE
        startTime.visibility = times
        endTime.visibility = times
        val rule = draft.rule
        repeatLabel.text = getString(if (rule == null) R.string.no_repeat else Repeat.of(rule)?.label ?: R.string.event_repeats)
        repeatButton.contentDescription = getString(if (rule == null) R.string.set_repeat else R.string.change_repeat)
        removeRepeatButton.visibility = if (rule != null) View.VISIBLE else View.GONE
        calendarLabel.text = calendars.find { it.id == draft.calendarId }?.name
        val reminder = draft.reminder
        reminderLabel.text = reminder?.let(format::reminder) ?: getString(R.string.no_reminder)
        reminderButton.contentDescription = getString(if (reminder == null) R.string.set_reminder else R.string.change_reminder)
        removeReminderButton.visibility = if (reminder != null) View.VISIBLE else View.GONE
        error.visibility = View.GONE
    }

    private fun moment(time: LocalDateTime): String {
        val day = format.compactDay(time.toLocalDate())
        return if (draft.allDay) day else "$day, ${format.time(time.toLocalTime())}"
    }

    private fun chosen(changed: EventDraft) {
        draft = changed
        show()
    }

    /** Moving the start keeps the event as long as it was, as the end most likely moves with it. */
    private fun moveStart(start: LocalDateTime): EventDraft {
        val length = Duration.between(draft.start, draft.end).coerceAtLeast(Duration.ZERO)
        return draft.copy(start = start, end = start.plus(length))
    }

    override fun save(): Boolean {
        if (!pickers.take()) return false
        val saving = edited()
        if (saving == opened) return true
        if (saving.endsBeforeItStarts) return complain(R.string.end_before_start)
        val writer = EventWriter.of(this)
        val reminderChanged = saving.reminder != shownReminder
        val id = eventId
        val savedId = when {
            id == null -> writer.insert(saving)?.also { EventWriter.setDefaultCalendar(this, saving.calendarId) } ?: return complain(R.string.not_saved)
            onlyThis -> writer.updateOccurrence(id, intent.getLongExtra(EXTRA_BEGIN, 0), saving, reminderChanged) ?: return complain(R.string.not_saved)
            else -> id.also { writer.update(it, saving, opened ?: saving, reminderChanged) }
        }
        val begin = if (saving.allDay) saving.start.toLocalDate().atStartOfDay(ZoneOffset.UTC) else saving.start.atZone(zone)
        setResult(RESULT_OK, Intent().putExtra(EXTRA_EVENT, savedId).putExtra(EXTRA_BEGIN, begin.toInstant().toEpochMilli()))
        return true
    }

    override fun shown() = listOf(edited(), pickers.shown)

    private fun edited() = draft.copy(title = titleField.text.toString().trim())

    private fun complain(message: Int): Boolean {
        error.setText(message)
        error.visibility = View.VISIBLE
        error.post { error.requestRectangleOnScreen(Rect(0, -dp(ERROR_CONTEXT_DP), error.width, error.height)) }
        return false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBundle(STATE_DRAFT, bundle(draft.copy(title = titleField.text.toString())))
        opened?.let { outState.putBundle(STATE_OPENED, bundle(it)) }
        shownReminder?.let { outState.putInt(STATE_SHOWN_REMINDER, it) }
        pickers.save(outState)
    }

    private fun restore(state: Bundle): EventDraft? {
        shownReminder = state.takeIf { it.containsKey(STATE_SHOWN_REMINDER) }?.getInt(STATE_SHOWN_REMINDER)
        opened = state.getBundle(STATE_OPENED)?.let(::draft)
        return state.getBundle(STATE_DRAFT)?.let(::draft)
    }

    private fun bundle(draft: EventDraft) = Bundle().apply {
        putString(STATE_TITLE, draft.title)
        putBoolean(STATE_ALL_DAY, draft.allDay)
        putString(STATE_START, draft.start.toString())
        putString(STATE_END, draft.end.toString())
        putLong(STATE_CALENDAR, draft.calendarId)
        draft.reminder?.let { putInt(STATE_REMINDER, it) }
        putString(STATE_RULE, draft.rule)
    }

    private fun draft(state: Bundle) = EventDraft(
        title = state.getString(STATE_TITLE).orEmpty(),
        allDay = state.getBoolean(STATE_ALL_DAY),
        start = LocalDateTime.parse(state.getString(STATE_START)),
        end = LocalDateTime.parse(state.getString(STATE_END)),
        calendarId = state.getLong(STATE_CALENDAR),
        reminder = state.takeIf { it.containsKey(STATE_REMINDER) }?.getInt(STATE_REMINDER),
        rule = state.getString(STATE_RULE),
    )

    private fun wide() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val EXTRA_EVENT = "event"
        private const val EXTRA_BEGIN = "begin"
        private const val EXTRA_DATE = "date"
        private const val EXTRA_ONLY_THIS = "only_this"
        private const val START_DATE = "start_date"
        private const val START_TIME = "start_time"
        private const val END_DATE = "end_date"
        private const val END_TIME = "end_time"
        private const val CALENDAR = "calendar"
        private const val REMINDER = "reminder"
        private const val REPEAT = "repeat"
        private const val STATE_TITLE = "title"
        private const val STATE_ALL_DAY = "all_day"
        private const val STATE_START = "start"
        private const val STATE_END = "end"
        private const val STATE_CALENDAR = "calendar"
        private const val STATE_REMINDER = "reminder"
        private const val STATE_RULE = "rule"
        private const val STATE_SHOWN_REMINDER = "shown_reminder"
        private const val STATE_DRAFT = "draft"
        private const val STATE_OPENED = "opened"
        private const val PADDING_DP = 16f
        private const val GAP_DP = 8f
        private const val ERROR_CONTEXT_DP = 100f
        private const val REPEATS_PER_ROW = 3

        fun create(context: Context, date: LocalDate): Intent = Intent(context, EditActivity::class.java).putExtra(EXTRA_DATE, date.toEpochDay())

        /** With [onlyThis] the occurrence at [begin] is changed apart from the rest of its series. */
        fun edit(context: Context, eventId: Long, begin: Long, onlyThis: Boolean = false): Intent =
            Intent(context, EditActivity::class.java).putExtra(EXTRA_EVENT, eventId).putExtra(EXTRA_BEGIN, begin).putExtra(EXTRA_ONLY_THIS, onlyThis)

        fun savedBegin(data: Intent?): Long? = data?.takeIf { it.hasExtra(EXTRA_BEGIN) }?.getLongExtra(EXTRA_BEGIN, 0)

        /** An occurrence changed on its own becomes an event of its own. */
        fun savedEvent(data: Intent?): Long? = data?.takeIf { it.hasExtra(EXTRA_EVENT) }?.getLongExtra(EXTRA_EVENT, 0)
    }
}
