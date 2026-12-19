package io.github.andreygladkov.inkclock.alarm

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.net.toUri
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.AutosaveActivity
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkButtonRow
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkScrollPager
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.TimeInput
import io.github.andreygladkov.ink.ui.addSection
import io.github.andreygladkov.ink.ui.confirmBeforeAction
import io.github.andreygladkov.inkclock.R
import java.time.DayOfWeek
import java.time.LocalTime
import kotlin.math.roundToInt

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
    private lateinit var ringtoneButton: InkButton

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
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(body())
        }
        val pager = InkScrollPager(this, scroll).apply {
            addStart(InkHeader.cancel(this@AlarmEditActivity, ::finish))
            addEnd(InkHeader.save(this@AlarmEditActivity, ::leave))
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header())
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(pager, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }, underKeyboard = pager)
        showRingtone()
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
    }

    private fun header() = InkHeader.of(this, getString(if (isNew) R.string.new_alarm else R.string.alarm), null)

    private fun body() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = dp(PADDING_DP)
        setPadding(padding, 0, padding, padding)
        time = TimeInput(this@AlarmEditActivity, LocalTime.of(original.hour, original.minute), labels.is24Hour, timeState)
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
        }
        addView(labelField, wide().apply { topMargin = dp(GAP_DP) })
        addSection(getString(R.string.sound))
        ringtoneButton = InkButton(this@AlarmEditActivity).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setOnClickListener { pickRingtone() }
        }
        addView(ringtoneButton, wide().apply { topMargin = dp(GAP_DP) })
        addView(InkSettings.onOff(this@AlarmEditActivity, R.string.vibrate, vibrates) { vibrates = it })
        if (!isNew || isRequested) addView(InkButton(this@AlarmEditActivity).apply {
            setText(R.string.delete)
            icon = R.drawable.ic_delete
            iconPosition = InkButton.IconPosition.START
            confirmBeforeAction(R.string.delete_confirm) {
                if (!isNew) AlarmActions.delete(this@AlarmEditActivity, original.id)
                finish()
            }
        }, wide().apply { topMargin = dp(SECTION_GAP_DP) })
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
        ringtoneButton.text = name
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
        val edited = original.copy(
            hour = chosen.hour,
            minute = chosen.minute,
            days = days,
            label = labelField.text.toString().trim(),
            ringtone = ringtone,
            vibrates = vibrates,
        )
        if (edited != original || isRequested) AlarmActions.save(this, edited.copy(isEnabled = true))
        return true
    }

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
        private const val SECTION_GAP_DP = 24f

        fun edit(context: Context, alarmId: Int): Intent = Intent(context, AlarmEditActivity::class.java).putExtra(EXTRA_ALARM_ID, alarmId)

        fun create(context: Context): Intent = Intent(context, AlarmEditActivity::class.java)

        fun request(context: Context, request: AlarmRequest): Intent = request.putInto(create(context))
    }
}
