package io.github.andreygladkov.inkbrowser.prompts

import android.annotation.SuppressLint
import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.DottedDrawable
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkbrowser.R
import io.github.andreygladkov.inkbrowser.privateIme
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

/** Lies over the page and its row, neither of which moves, and shows the page's question as a block below or a whole list. */
@SuppressLint("ViewConstructor")
class PromptPanel(context: Context, private val onChooseFile: (Question.Files) -> Unit, private val onTakePhoto: (Question.Files) -> Unit) : FrameLayout(context) {
    private var question: Question? = null
    private var typing: View? = null
    private val gapPx = (GAP_DP * resources.displayMetrics.density).roundToInt()

    init {
        isVisible = false
        setOnClickListener { if (question is Question.Choice || question is Question.Files) cancel() }
    }

    /** Of the page whose question it is. */
    var isPrivate = false

    fun show(asked: Question?) {
        if (asked === question) return
        if (question != null) keyboard().hideSoftInputFromWindow(windowToken, 0)
        question = asked
        typing = null
        removeAllViews()
        isVisible = asked != null
        when (asked) {
            is Question.Choice -> if (asked.options.size > SHORT_LIST || asked.typed != null) fill(OptionList(context, asked, isPrivate)) else showChoice(asked)
            is Question.Message -> showMessage(asked)
            is Question.Moment -> showMoment(asked, isTimeAsked = !asked.request.kind.hasDay)
            is Question.Files -> showFiles(asked)
            null -> Unit
        }
    }

    fun cancel() {
        question?.onCancel?.invoke()
    }

    fun turnPage(by: Int) {
        (getChildAt(0) as? OptionList)?.turnPage(by)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) typing?.let { post { keyboard().showSoftInput(it, 0) } }
    }

    private fun showChoice(asked: Question.Choice) {
        val picks = OptionPicks(asked)
        val rows = lines()
        fun draw() {
            rows.removeAllViews()
            if (asked.title.isNotBlank()) rows.addView(optionRow(context, Option("", asked.title, isHeading = true), isChosen = false, isMultiple = false) {})
            asked.options.forEach { option -> rows.addView(optionRow(context, option, picks.has(option), asked.isMultiple) { if (picks.tap(option)) draw() }, wide()) }
        }
        draw()
        settle(PromptSheet(context, rows, isPadded = false, R.string.prompt_done.takeIf { asked.isMultiple }, InkR.string.editor_cancel, picks::confirm, asked.onCancel))
    }

    private fun showMessage(asked: Question.Message) {
        val content = column()
        content.addView(InkTextView(context).apply {
            text = asked.heading
            textScale = InkStyle.SECONDARY_SCALE
        }, wide())
        content.addView(InkTextView(context).apply {
            text = asked.text
            isBold = asked.text.length < SHORT_TEXT
        }, wide().apply { topMargin = gapPx })
        val fields = asked.fields.map(::field)
        fields.forEach { content.addView(it, wide().apply { topMargin = gapPx }) }
        val confirm = { asked.onConfirm(fields.map { it.text.toString() }) }
        fields.lastOrNull()?.setOnEditorActionListener { _, _, _ ->
            confirm()
            true
        }
        asked.onSilence?.let { silence ->
            content.addView(InkButton(context).apply {
                setText(R.string.prompt_silence)
                isBordered = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPadding(0, paddingTop, 0, paddingBottom)
                setOnClickListener { silence() }
            }, wide().apply { topMargin = gapPx })
        }
        settle(PromptSheet(context, content, isPadded = true, asked.confirm, asked.cancel, confirm, asked.onCancel))
        (fields.firstOrNull { it.text.isNullOrEmpty() } ?: fields.firstOrNull())?.let(::typeInto)
    }

    private fun field(asked: Question.Field) = InkEditText(context).apply {
        isBordered = true
        asked.hint?.let {
            hint = context.getString(it)
            contentDescription = hint
        }
        if (asked.isSecret) {
            val font = typeface
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            typeface = font
        }
        imeOptions = (if (asked.isSecret || asked.hint == null) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT) or EditorInfo.IME_FLAG_NO_EXTRACT_UI or privateIme(isPrivate)
        setText(asked.value)
        setSelection(text.length)
    }

    private fun typeInto(field: InkEditText) {
        field.requestFocus()
        typing = field
        if (hasWindowFocus()) post { keyboard().showSoftInput(field, 0) }
    }

    /** The day has no ✓ as a tap takes it, so the block is made anew once the time is asked for. */
    private fun showMoment(asked: Question.Moment, isTimeAsked: Boolean) {
        var isShown = false
        lateinit var picker: MomentPicker
        fun put(hasConfirm: Boolean) {
            (picker.parent as? ViewGroup)?.removeView(picker)
            removeAllViews()
            settle(PromptSheet(context, picker, isPadded = true, R.string.prompt_done.takeIf { hasConfirm }, InkR.string.editor_cancel, picker::confirm, asked.onCancel))
        }
        picker = MomentPicker(context, asked) { if (isShown) put(hasConfirm = true) }
        put(isTimeAsked)
        isShown = true
    }

    private fun showFiles(asked: Question.Files) {
        if (asked.isAskedElsewhere) {
            isVisible = false
            return
        }
        val choose = { ask: (Question.Files) -> Unit ->
            asked.isAskedElsewhere = true
            isVisible = false
            ask(asked)
        }
        when (asked.camera) {
            Question.Camera.NONE -> choose(onChooseFile)
            Question.Camera.WANTED -> choose(onTakePhoto)
            Question.Camera.OFFERED -> {
                val rows = lines()
                listOf(R.string.prompt_photo to onTakePhoto, R.string.prompt_file to onChooseFile).forEach { (label, ask) ->
                    rows.addView(optionRow(context, Option("", context.getString(label)), isChosen = false, isMultiple = false) { choose(ask) }, wide())
                }
                settle(PromptSheet(context, rows, isPadded = false, null, InkR.string.editor_cancel, {}, asked.onCancel))
            }
        }
    }

    private fun lines() = column().apply {
        dividerDrawable = DottedDrawable(context)
        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
    }

    private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    private fun wide() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun settle(view: View) = addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

    private fun fill(view: View) = addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

    private fun keyboard() = context.getSystemService(InputMethodManager::class.java)

    private companion object {
        const val SHORT_LIST = 6
        const val SHORT_TEXT = 120
        const val GAP_DP = 12f
    }
}
