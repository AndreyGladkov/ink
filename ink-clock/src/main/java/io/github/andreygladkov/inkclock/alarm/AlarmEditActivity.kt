package io.github.andreygladkov.inkclock.alarm

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.net.toUri
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.AutosaveActivity
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkButtonRow
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkScrollPager
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.TimeInput
import io.github.andreygladkov.ink.ui.addSection
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.ink.ui.valueRow
import io.github.andreygladkov.inkclock.R
import java.time.DayOfWeek
import java.time.LocalTime
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class AlarmEditActivity : AutosaveActivity() {
    private lateinit var labels: AlarmLabels
    private lateinit var original: Alarm
    private var isNew = false
    private var isRequested = false
    private var timeState: Bundle? = null
    private lateinit var time: TimeInput
    private var days = emptySet<DayOfWeek>()
    private var ringtone: Ringtone = Ringtone.Default
    private var vibrates = true
    private lateinit var labelField: InkEditText
    private lateinit var ringtoneLabel: InkTextView
    private lateinit var enabledToggle: InkButton
    private lateinit var saveButton: InkButton
    private lateinit var deleteAction: InkActionMenu
    private lateinit var cancelButton: InkButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        labels = AlarmLabels(this)
        val store = AlarmStore.of(this)
        val existing = intent.getIntExtra(EXTRA_ALARM_ID, -1).takeIf { it >= 0 }?.let(store::get)
        isNew = existing == null
        val request = AlarmRequest.from(intent)
        isRequested = isNew && request.hour != null
        original = existing ?: request.toAlarm(store.nextId()).copy(hour = request.hour ?: DEFAULT_HOUR)
        days = savedInstanceState?.getIntArray(STATE_DAYS)?.map(DayOfWeek::of)?.toSet() ?: original.days
        ringtone = savedInstanceState?.let(::restoredRingtone) ?: original.ringtone
        vibrates = savedInstanceState?.getBoolean(STATE_VIBRATES, original.vibrates) ?: original.vibrates
        timeState = savedInstanceState?.getBundle(STATE_TIME)
        createPageActions()
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(body())
        }
        val pager = InkScrollPager(this, scroll).apply {
            listOf(enabledToggle, saveButton).forEach(::addStart)
            listOf(deleteAction, cancelButton).forEach(::addEnd)
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header())
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(pager, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }, underKeyboard = pager)
        showRingtone()
        showPageActions()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_RINGTONE || resultCode != RESULT_OK || data == null) return
        @Suppress("DEPRECATION")
        val picked = data.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        ringtone = when (picked) {
            null -> Ringtone.Silent
            Settings.System.DEFAULT_ALARM_ALERT_URI -> Ringtone.Default
            else -> Ringtone.Sound(picked.toString())
        }
        showRingtone()
        showPageActions()
    }

    private fun createPageActions() {
        enabledToggle = iconButton(this, 0, getString(R.string.toggle_alarm, labels.time(original.hour, original.minute))).apply {
            setOnClickListener { toggleEnabled() }
        }
        saveButton = InkHeader.save(this, ::leave)
        deleteAction = InkActionMenu(this).apply {
            actions = listOf(InkAction(InkR.drawable.ic_delete, getString(R.string.delete), getString(R.string.delete_confirm), ::delete))
        }
        cancelButton = InkHeader.cancel(this, ::finish)
    }

    /** An alarm only looked at can be switched or deleted at once; the first edit puts Save and Cancel in the same places. */
    private fun showPageActions() {
        val isEditing = isNew || isEdited()
        enabledToggle.showEnabled(original.isEnabled)
        enabledToggle.visibility = if (isEditing) View.GONE else View.VISIBLE
        deleteAction.visibility = enabledToggle.visibility
        saveButton.visibility = if (isEditing) View.VISIBLE else View.GONE
        cancelButton.visibility = saveButton.visibility
    }

    private fun isEdited(): Boolean {
        val (hour, minute) = time.entry.toHourMinute() ?: return true
        return edited(hour, minute) != original.copy(label = original.label.trim())
    }

    private fun toggleEnabled() {
        original = original.copy(isEnabled = !original.isEnabled, snoozedUntil = null)
        AlarmActions.save(this, original)
        showPageActions()
    }

    private fun delete() {
        AlarmActions.delete(this, original.id)
        finish()
    }

    private fun header() = InkHeader.of(this, getString(if (isNew) R.string.new_alarm else R.string.alarm), null)

    private fun body() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = dp(PADDING_DP)
        setPadding(padding, 0, padding, padding)
        time = TimeInput(this@AlarmEditActivity, LocalTime.of(original.hour, original.minute), labels.is24Hour, timeState)
        time.onChanged = ::showPageActions
        if (isNew && !isRequested) time.showKeyboard()
        addView(time, wide())
        addSection(getString(R.string.repeat))
        addView(dayButtons(), wide().apply { topMargin = dp(GAP_DP) })
        addSection(getString(R.string.label))
        labelField = InkEditText(this@AlarmEditActivity).apply {
            isBordered = true
            setText(original.label)
            hint = getString(R.string.label_hint)
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            wrapLine()
            doAfterTextChanged { showPageActions() }
        }
        addView(labelField, wide().apply { topMargin = dp(GAP_DP) })
        addSection(getString(R.string.sound))
        ringtoneLabel = InkTextView(this@AlarmEditActivity).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        val change = iconButton(this@AlarmEditActivity, R.drawable.ic_edit, getString(R.string.change_sound)).apply { setOnClickListener { pickRingtone() } }
        addView(valueRow(this@AlarmEditActivity, ringtoneLabel, change), wide())
        addView(InkSettings.onOff(this@AlarmEditActivity, R.string.vibrate, vibrates) {
            vibrates = it
            showPageActions()
        })
    }

    /** The days share their borders as one block, so the week reads as a single row of choices. */
    private fun dayButtons(): View {
        val sharedBorder = (InkStyle.LINE_DP * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        val row = InkButtonRow(this, -sharedBorder, InkStyle.SECONDARY_SCALE)
        labels.week.forEachIndexed { index, day ->
            row.addButton(InkButton(this).apply {
                text = labels.day(day)
                setPadding(0, paddingTop, 0, paddingBottom)
                isJoinedStart = index > 0
                isJoinedEnd = index < labels.week.lastIndex
                isSelected = day in days
                setOnClickListener {
                    days = if (day in days) days - day else days + day
                    isSelected = day in days
                    showPageActions()
                }
            })
        }
        return row
    }

    private fun showRingtone() {
        val name = when (val current = ringtone) {
            Ringtone.Default -> getString(R.string.ringtone_default)
            Ringtone.Silent -> getString(R.string.ringtone_silent)
            is Ringtone.Sound -> runCatching { RingtoneManager.getRingtone(this, current.uri.toUri())?.getTitle(this) }.getOrNull()
                ?: getString(R.string.ringtone_other)
        }
        ringtoneLabel.text = name
    }

    @Suppress("DEPRECATION")
    private fun pickRingtone() {
        val existing = when (val current = ringtone) {
            Ringtone.Default -> Settings.System.DEFAULT_ALARM_ALERT_URI
            Ringtone.Silent -> null
            is Ringtone.Sound -> current.uri.toUri()
        }
        startActivityForResult(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing), REQUEST_RINGTONE)
    }

    override fun save(): Boolean {
        val chosen = time.time() ?: return false
        val edited = edited(chosen.hour, chosen.minute)
        if (edited != original || isRequested) AlarmActions.save(this, edited.copy(isEnabled = true))
        return true
    }

    private fun edited(hour: Int, minute: Int) = original.copy(
        hour = hour,
        minute = minute,
        days = days,
        label = labelField.text.toString().trim(),
        ringtone = ringtone,
        vibrates = vibrates,
    )

    override fun shown() = listOf(time.entry, days, labelField.text.toString(), ringtone, vibrates)

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBundle(STATE_TIME, time.entry.state())
        outState.putIntArray(STATE_DAYS, days.map { it.value }.toIntArray())
        outState.putString(STATE_LABEL, labelField.text.toString())
        when (val current = ringtone) {
            Ringtone.Default -> Unit
            Ringtone.Silent -> outState.putBoolean(STATE_SILENT, true)
            is Ringtone.Sound -> outState.putString(STATE_RINGTONE, current.uri)
        }
        outState.putBoolean(STATE_VIBRATES, vibrates)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        savedInstanceState.getString(STATE_LABEL)?.let(labelField::setText)
    }

    private fun restoredRingtone(state: Bundle): Ringtone = when {
        state.getBoolean(STATE_SILENT) -> Ringtone.Silent
        state.containsKey(STATE_RINGTONE) -> Ringtone.Sound(state.getString(STATE_RINGTONE).orEmpty())
        else -> Ringtone.Default
    }

    private fun wide() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val EXTRA_ALARM_ID = "alarm_id"
        private const val STATE_TIME = "time"
        private const val STATE_DAYS = "days"
        private const val STATE_LABEL = "label"
        private const val STATE_SILENT = "silent"
        private const val STATE_RINGTONE = "ringtone"
        private const val STATE_VIBRATES = "vibrates"
        private const val REQUEST_RINGTONE = 1
        private const val DEFAULT_HOUR = 7
        private const val PADDING_DP = 16f
        private const val GAP_DP = 8f

        fun edit(context: Context, alarmId: Int): Intent = Intent(context, AlarmEditActivity::class.java).putExtra(EXTRA_ALARM_ID, alarmId)

        fun create(context: Context): Intent = Intent(context, AlarmEditActivity::class.java)

        fun request(context: Context, request: AlarmRequest): Intent = request.putInto(create(context))
    }
}
