package io.github.andreygladkov.inkbrowser.prompts

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkbrowser.R
import io.github.andreygladkov.inkbrowser.privateIme
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

/** The options picked so far; in a list of one the first tap is the answer. */
class OptionPicks(private val question: Question.Choice) {
    private val chosen = question.picked

    fun has(option: Option) = option.id in chosen

    /** True when the list has to be drawn again. */
    fun tap(option: Option): Boolean {
        if (!question.isMultiple) {
            question.onChosen(listOf(option.id))
            return false
        }
        question.isTouched = true
        if (!chosen.remove(option.id)) chosen += option.id
        return true
    }

    fun confirm() = question.onChosen(question.options.map { it.id }.filter { it in chosen })
}

fun optionRow(context: Context, option: Option, isChosen: Boolean, isMultiple: Boolean, onTap: () -> Unit): View {
    if (option.isHeading) return InkTextView(context).apply {
        text = option.label
        isBold = true
        textScale = InkStyle.SECONDARY_SCALE
        val side = (InkButton.PADDING_DP * resources.displayMetrics.density).roundToInt()
        setPadding(side, side, side, side / 2)
    }
    return InkButton(context).apply {
        text = when {
            !option.isEnabled -> context.getString(R.string.prompt_unavailable, option.label)
            isChosen && !isMultiple -> "${option.label}  ✓"
            else -> option.label
        }
        if (isMultiple) {
            icon = if (isChosen) InkR.drawable.ic_check_box else InkR.drawable.ic_check_box_blank
            iconPosition = InkButton.IconPosition.START
        }
        isBordered = false
        isBold = isChosen
        isEnabled = option.isEnabled
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setOnClickListener { onTap() }
    }
}

/** A long list over the whole screen, opened on the page of the chosen option, with a field to find one by its name. */
@SuppressLint("ViewConstructor")
class OptionList(context: Context, private val question: Question.Choice, isPrivate: Boolean) : LinearLayout(context) {
    private val picks = OptionPicks(question)
    private val list = InkPagedList(context)
    private var shown = question.options
    private val field = InkEditText(context).apply {
        isBordered = true
        hint = context.getString(if (question.typed == null) R.string.prompt_find else R.string.prompt_find_color)
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or privateIme(isPrivate)
        doAfterTextChanged { find(it.toString()) }
        setOnEditorActionListener { _, _, _ ->
            context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
            true
        }
    }

    init {
        orientation = VERTICAL
        isClickable = true
        setBackgroundColor(InkStyle.of(context).background)
        addView(InkHeader.ofField(context, field))
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        if (question.isMultiple) list.addFooterView(InkHeader.button(context, InkR.drawable.ic_check, context.getString(R.string.prompt_done), picks::confirm), atStart = true)
        list.addFooterView(InkHeader.cancel(context, question.onCancel))
        list.setAdapter(rows(), shown.indexOfFirst(picks::has).coerceAtLeast(0))
        if (question.query.isNotEmpty()) field.setText(question.query)
    }

    fun turnPage(by: Int) = list.turnPage(by)

    private fun find(query: String) {
        question.query = query
        shown = listOfNotNull(question.typed?.invoke(query)) + question.options.matching(query)
        list.setAdapter(rows())
    }

    private fun rows(): InkPagedList.Adapter = object : InkPagedList.Adapter {
        private val options = shown
        override val count = options.size
        override val spreads = false
        override fun itemId(position: Int) = position.toLong()
        override fun createView(position: Int): View = options[position].let { option ->
            optionRow(context, option, picks.has(option), question.isMultiple) { if (picks.tap(option)) list.replaceAdapter(rows(), position) }
        }
    }
}
