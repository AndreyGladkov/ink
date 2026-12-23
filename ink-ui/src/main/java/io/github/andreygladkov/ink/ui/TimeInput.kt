package io.github.andreygladkov.ink.ui

import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkStyle
import java.time.LocalTime

class TimeInput(context: Context, initial: LocalTime, is24Hour: Boolean, state: Bundle? = null) : LinearLayout(context) {
    private val opened = TimeEntry.of(initial.hour, initial.minute, is24Hour)
    var entry = state?.let(opened::restored) ?: opened
        private set
    val isChanged get() = entry != opened
    private val shown = DigitField(context, onKey = { change(entry.type(it)) }, onErase = { change(entry.erase()) }).apply {
        textScale = TIME_SCALE
        isBold = true
        gravity = Gravity.CENTER_HORIZONTAL
    }
    private val error = InkTextView(context).apply {
        setText(R.string.time_invalid)
        textScale = InkStyle.SECONDARY_SCALE
        gravity = Gravity.CENTER_HORIZONTAL
        visibility = View.INVISIBLE
    }

    init {
        orientation = VERTICAL
        addView(shown, wide())
        addView(error, wide())
        if (!is24Hour) addView(InkChoiceRow(context, context.getString(R.string.half_of_day),
            listOf(false to context.getString(R.string.am), true to context.getString(R.string.pm)), entry.isPm) { pm ->
                entry = entry.copy(isPm = pm)
                onChanged?.invoke()
            })
        show()
    }

    var onChanged: (() -> Unit)? = null

    var onDone: (() -> Unit)?
        get() = shown.onDone
        set(value) {
            shown.onDone = value
        }

    fun showKeyboard() = shown.showKeyboard()

    fun hideKeyboard() = shown.hideKeyboard()

    fun time(): LocalTime? {
        val (hour, minute) = entry.toHourMinute() ?: run {
            error.visibility = View.VISIBLE
            return null
        }
        return LocalTime.of(hour, minute)
    }

    private fun change(changed: TimeEntry) {
        entry = changed
        show()
        onChanged?.invoke()
    }

    private fun show() {
        shown.text = entry.display()
        error.visibility = View.INVISIBLE
    }

    private fun wide() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    private companion object {
        const val TIME_SCALE = 3f
    }
}

data class TimeEntry(val entry: DigitEntry, val is24Hour: Boolean, val isPm: Boolean, val isFresh: Boolean) {
    fun type(key: String) = copy(entry = (if (isFresh) entry.copy(digits = "") else entry).type(key), isFresh = false)

    fun erase() = copy(entry = if (isFresh) entry.copy(digits = "") else entry.erase(), isFresh = false)

    fun display(): String = entry.groups().let { (hours, minutes) -> "%02d:%02d".format(hours, minutes) }

    fun state() = Bundle().apply {
        putString(STATE_DIGITS, entry.digits)
        putBoolean(STATE_PM, isPm)
        putBoolean(STATE_FRESH, isFresh)
    }

    fun restored(state: Bundle) = copy(
        entry = entry.copy(digits = state.getString(STATE_DIGITS) ?: entry.digits),
        isPm = state.getBoolean(STATE_PM, isPm),
        isFresh = state.getBoolean(STATE_FRESH, isFresh),
    )

    fun toHourMinute(): Pair<Int, Int>? {
        val (hours, minutes) = entry.groups()
        if (minutes > 59) return null
        return when {
            is24Hour -> hours.takeIf { it <= 23 }?.let { it to minutes }
            hours in 1..12 -> (hours % 12 + if (isPm) 12 else 0) to minutes
            else -> null
        }
    }

    companion object {
        private const val STATE_DIGITS = "digits"
        private const val STATE_PM = "pm"
        private const val STATE_FRESH = "fresh"

        fun of(hour: Int, minute: Int, is24Hour: Boolean): TimeEntry {
            val shown = if (is24Hour) hour else (hour % 12).takeIf { it != 0 } ?: 12
            return TimeEntry(DigitEntry.of(4, shown, minute), is24Hour, isPm = hour >= 12, isFresh = true)
        }
    }
}
