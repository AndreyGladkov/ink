package io.github.andreygladkov.inkbrowser.prompts

import android.annotation.SuppressLint
import android.content.Context
import android.text.format.DateFormat
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.ui.DateInput
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.TimeInput
import io.github.andreygladkov.inkbrowser.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A day is taken with a tap; for a date with a time the time is asked for after it. */
@SuppressLint("ViewConstructor")
class MomentPicker(context: Context, private val question: Question.Moment, private val onTimeAsked: () -> Unit) : LinearLayout(context) {
    private val request = question.request
    private val title = InkTextView(context).apply { isBold = true }
    private val slot = FrameLayout(context)
    private val refusal = InkTextView(context).apply {
        setText(R.string.prompt_out_of_range)
        isVisible = false
    }
    private var day: LocalDate? = null
    private var time: TimeInput? = null

    init {
        orientation = VERTICAL
        addView(title)
        addView(slot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(refusal)
        if (request.value.isNotEmpty()) addView(InkButton(context).apply {
            setText(R.string.prompt_clear)
            isBordered = false
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(0, paddingTop, 0, paddingBottom)
            setOnClickListener { answer("") }
        })
        if (request.kind.hasDay) askDay() else askTime()
    }

    fun confirm() {
        val chosen = time?.time() ?: return
        val answer = request.answer(day, chosen)
        if (request.allowsTime(answer)) answer(answer) else refusal.isVisible = true
    }

    private fun askDay() {
        title.setText(when (request.kind) {
            MomentRequest.Kind.MONTH -> R.string.prompt_month
            MomentRequest.Kind.WEEK -> R.string.prompt_week
            else -> R.string.prompt_date
        })
        val today = LocalDate.now()
        val days = DateInput(context, request.day, today).apply {
            month = request.firstMonth(today)
            onDay = ::takeDay
        }
        slot.addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(YearField(context, days))
            addView(days)
        })
    }

    private fun takeDay(chosen: LocalDate) {
        val answer = if (request.kind.hasTime) chosen.toString() else request.answer(chosen, null)
        refusal.isVisible = !request.allows(answer)
        if (refusal.isVisible) return
        if (!request.kind.hasTime) return answer(answer)
        day = chosen
        askTime()
    }

    private fun askTime() {
        title.text = day?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(resources.configuration.locales[0])) ?: context.getString(R.string.prompt_time)
        slot.removeAllViews()
        val input = TimeInput(context, request.time ?: LocalTime.now(), DateFormat.is24HourFormat(context)).apply {
            onDone = ::confirm
            onChanged = { refusal.isVisible = false }
        }
        time = input
        slot.addView(input)
        onTimeAsked()
        input.showKeyboard()
    }

    private fun answer(value: String) {
        time?.hideKeyboard()
        question.onChosen(value)
    }
}
