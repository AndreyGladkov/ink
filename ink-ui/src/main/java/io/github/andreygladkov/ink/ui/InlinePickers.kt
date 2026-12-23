package io.github.andreygladkov.ink.ui

import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.andreygladkov.ink.eink.InkStyle
import java.time.LocalDate
import java.time.LocalTime

/**
 * Date, time, option and list pickers that open under the button asking for them, on the same screen, one at a time. A tapped day
 * is taken at once. A time is taken with ✓, when its button is tapped again, or when something else needs the screen;
 * a time that does not exist keeps its picker open with the error, except that tapping its button again drops it.
 */
class InlinePickers(private val context: Context, private val gapPx: Int) {
    private class Editor(val view: View, val shown: () -> Any?, val take: () -> (() -> Unit)?, val state: () -> Bundle, val dismiss: () -> Unit = {})

    private class Picker(val button: InkButton, val slot: FrameLayout, val open: (Bundle?) -> Editor)

    private val pickers = mutableMapOf<String, Picker>()
    private var openKey: String? = null
    private var editor: Editor? = null

    /** Told the key of the picker that opened, or null once it closed. */
    var onOpenChanged: ((String?) -> Unit)? = null

    val isOpen get() = openKey != null

    private var scroll: ScrollView? = null

    /** The keyboard takes its room only after the picker has opened, and may then cover it. */
    private val revealWhenResized = View.OnLayoutChangeListener { view, _, top, _, bottom, _, oldTop, _, oldBottom ->
        if (bottom - top != oldBottom - oldTop) view.post(::reveal)
    }

    /** What is being typed, so a screen can tell an edit in progress from one it already refused. */
    val shown: Any? get() = editor?.shown?.invoke()

    /** A place for the picker under [button], which opens it when tapped. */
    fun time(key: String, button: InkButton, current: () -> LocalTime, onChosen: (LocalTime) -> Unit): FrameLayout =
        add(key, button) { state ->
            val input = TimeInput(context, current(), DateFormat.is24HourFormat(context), state).apply { onDone = { take() } }
            input.showKeyboard()
            Editor(input, { input.entry }, { if (!input.isChanged) ({}) else input.time()?.let { time -> { onChosen(time) } } }, { input.entry.state() }, input::hideKeyboard)
        }

    /** A place for the picker under [button], which opens it when tapped. */
    fun date(key: String, button: InkButton, current: () -> LocalDate?, today: () -> LocalDate, onChosen: (LocalDate) -> Unit): FrameLayout =
        add(key, button) { state ->
            val input = DateInput(context, current(), today(), state).apply {
                onDay = { date ->
                    close()
                    onChosen(date)
                }
            }
            Editor(input, { null }, { {} }, input::state)
        }

    /** A place for [options] under [button], [perRow] to a row, which opens when it is tapped; a tapped option is taken at once. */
    fun <T> options(key: String, button: InkButton, options: List<Pair<T, String>>, perRow: Int, current: () -> T?, onChosen: (T) -> Unit): FrameLayout =
        add(key, button) { _ ->
            val chosen = current()
            val rows = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                options.chunked(perRow).forEachIndexed { index, row ->
                    addView(InkButtonRow(context, gapPx / 2, InkStyle.SECONDARY_SCALE).apply {
                        row.forEach { (value, label) -> addButton(option(label, value == chosen) { onChosen(value) }) }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (index > 0) topMargin = gapPx / 2 })
                }
            }
            Editor(rows, { null }, { {} }, ::Bundle)
        }

    /** A list of [options] under [button], one to a line as in a drop-down, the current one in bold; a tapped option is taken at once. */
    fun <T> list(key: String, button: InkButton, options: List<Pair<T, String>>, current: () -> T?, onChosen: (T) -> Unit): FrameLayout =
        add(key, button) { _ ->
            val chosen = current()
            val rows = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                dividerDrawable = DottedDrawable(context)
                showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE or LinearLayout.SHOW_DIVIDER_END
                options.forEach { (value, label) ->
                    addView(option(label, isChosen = false) { onChosen(value) }.apply {
                        isBordered = false
                        isBold = value == chosen
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
            }
            Editor(rows, { null }, { {} }, ::Bundle)
        }

    /** Takes what the open picker holds and closes it; false while it holds a time that does not exist. */
    fun take(): Boolean {
        val chosen = editor?.take?.invoke() ?: return editor == null
        close()
        chosen()
        return true
    }

    fun close() {
        val key = openKey ?: return
        val picker = pickers.getValue(key)
        editor?.dismiss?.invoke()
        picker.slot.removeAllViews()
        picker.button.isSelected = false
        openKey = null
        editor = null
        scroll?.removeOnLayoutChangeListener(revealWhenResized)
        scroll = null
        onOpenChanged?.invoke(null)
    }

    fun save(outState: Bundle) {
        val key = openKey ?: return
        outState.putString(STATE_OPEN, key)
        editor?.let { outState.putBundle(STATE_PICKER, it.state()) }
    }

    fun restore(savedInstanceState: Bundle?) {
        val key = savedInstanceState?.getString(STATE_OPEN)?.takeIf { it in pickers } ?: return
        open(key, savedInstanceState.getBundle(STATE_PICKER))
    }

    private fun option(label: String, isChosen: Boolean, onChosen: () -> Unit) = InkButton(context).apply {
        text = label
        isSelected = isChosen
        setOnClickListener {
            close()
            onChosen()
        }
    }

    private fun add(key: String, button: InkButton, open: (Bundle?) -> Editor): FrameLayout {
        val slot = FrameLayout(context).apply { keepsWithPrevious = true }
        pickers[key] = Picker(button, slot, open)
        button.setOnClickListener { toggle(key) }
        return slot
    }

    private fun toggle(key: String) {
        if (openKey == key) {
            if (!take()) close()
            return
        }
        if (take()) open(key, null)
    }

    private fun open(key: String, state: Bundle?) {
        val picker = pickers.getValue(key)
        val opened = picker.open(state)
        picker.slot.addView(opened.view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = gapPx })
        picker.button.isSelected = true
        openKey = key
        editor = opened
        scroll = generateSequence(picker.slot.parent) { it.parent }.filterIsInstance<ScrollView>().firstOrNull()
        scroll?.addOnLayoutChangeListener(revealWhenResized)
        onOpenChanged?.invoke(key)
        opened.view.post(::reveal)
    }

    private fun reveal() {
        val view = editor?.view ?: return
        val above = pickers.getValue(openKey ?: return).button.height + gapPx
        val room = scroll?.height ?: 0
        if (view is DateInput && room > 0) view.fitHeight(room - above)
        view.requestRectangleOnScreen(Rect(0, -above, view.width, view.height))
    }

    private companion object {
        const val STATE_OPEN = "inline_picker"
        const val STATE_PICKER = "inline_picker_state"
    }
}
