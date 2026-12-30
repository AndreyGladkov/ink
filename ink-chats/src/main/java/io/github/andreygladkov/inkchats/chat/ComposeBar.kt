package io.github.andreygladkov.inkchats.chat

import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkchats.R
import kotlin.math.roundToInt

class ComposeBar(context: Context, onSend: (String) -> Unit, onRecord: () -> Unit, onKeyboard: () -> Unit) : LinearLayout(context) {
    val field = InkEditText(context).apply {
        isBordered = true
        isSingleLine = false
        maxLines = MAX_LINES
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        contentDescription = context.getString(R.string.message_field)
    }

    private val send = iconButton(context, R.drawable.ic_send, context.getString(R.string.send)).apply {
        setOnClickListener {
            val text = field.text.toString().trim()
            if (text.isNotEmpty()) onSend(text)
        }
    }
    private val record = iconButton(context, R.drawable.ic_mic, context.getString(R.string.voice_record)).apply { setOnClickListener { onRecord() } }
    private val keyboard = iconButton(context, R.drawable.ic_bot_keyboard, context.getString(R.string.bot_buttons)).apply {
        isVisible = false
        setOnClickListener { onKeyboard() }
    }

    /** Whether a bot has buttons to show in place of the letters. */
    var hasKeyboard: Boolean
        get() = keyboard.isVisible
        set(value) {
            keyboard.isVisible = value
        }

    var canRecord = false
        set(value) {
            field = value
            showButton()
        }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.BOTTOM
        val gap = (GAP_DP * resources.displayMetrics.density).roundToInt()
        setPadding(gap, gap, gap, gap)
        addView(keyboard)
        addView(field, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(send)
        addView(record)
        field.doAfterTextChanged { showButton() }
        showButton()
    }

    private fun showButton() {
        val isRecording = canRecord && field.text.isNullOrBlank()
        record.isVisible = isRecording
        send.isVisible = !isRecording
    }

    private companion object {
        const val MAX_LINES = 5
        const val GAP_DP = 8f
    }
}
