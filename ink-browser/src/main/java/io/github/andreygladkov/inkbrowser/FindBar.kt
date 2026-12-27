package io.github.andreygladkov.inkbrowser

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.iconButton
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

/** Takes the place of the page row while words are looked for on the page; its arrows stand where the page buttons were and lead from one match to another. */
@SuppressLint("ViewConstructor")
class FindBar(context: Context, private val onClosed: () -> Unit) : LinearLayout(context) {
    interface Words {
        fun find(words: String, isBackwards: Boolean, onFound: (Matches) -> Unit)
        fun clear()
    }

    /** A [total] below zero is of a page with more matches than the engine counts. */
    data class Matches(val current: Int, val total: Int)

    private var page: Words? = null
    private var cleared = 0
    private var sought = ""
    private var isMissing = false
    private var wantsKeyboard = false
    private val density = resources.displayMetrics.density
    private val field = InkEditText(context).apply {
        isBordered = true
        hint = context.getString(R.string.find)
        contentDescription = hint
        imeOptions = IME
        setOnEditorActionListener { _, _, _ ->
            seekTyped()
            hideKeyboard()
            true
        }
        doAfterTextChanged {
            removeCallbacks(seek)
            postDelayed(seek, SEEK_AFTER_MS)
        }
    }
    private val previous = matchButton(InkR.drawable.ic_page_up, R.string.find_previous, -1)
    private val next = matchButton(InkR.drawable.ic_page_down, R.string.find_next, 1)
    private val label = InkTextView(context).apply {
        gravity = Gravity.CENTER
        textScale = InkStyle.SECONDARY_SCALE
        maxLines = 1
    }

    /** Typing goes on for a moment before the page is redrawn for it. */
    private val seek = Runnable { seekTyped() }

    val isOpen get() = page != null

    init {
        orientation = VERTICAL
        isVisible = false
        val padding = (PADDING_DP * density).roundToInt()
        addView(LinearLayout(context).apply {
            setPadding(padding, padding, padding, padding)
            addView(field, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(View(context), LayoutParams((InkButton.MIN_HEIGHT_DP * density).roundToInt(), 1))
            addView(previous)
            addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(next)
            addView(iconButton(context, InkR.drawable.ic_close, context.getString(R.string.find_close)).apply { setOnClickListener { close() } })
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun open(words: Words, isPrivate: Boolean) {
        field.imeOptions = IME or privateIme(isPrivate)
        page = words
        isVisible = true
        field.setText("")
        show(null)
        field.requestFocus()
        wantsKeyboard = true
        if (hasWindowFocus()) showKeyboard()
    }

    fun close() {
        val searched = page ?: return
        page = null
        cleared++
        sought = ""
        field.removeCallbacks(seek)
        wantsKeyboard = false
        hideKeyboard()
        isVisible = false
        searched.clear()
        onClosed()
    }

    fun turn(by: Int) {
        if (field.text.toString() != sought) return seekTyped()
        if (sought.isNotEmpty() && !isMissing) find(isBackwards = by < 0)
    }

    private fun seekTyped() {
        field.removeCallbacks(seek)
        val typed = field.text.toString()
        if (typed == sought) return
        sought = typed
        if (typed.isEmpty()) {
            cleared++
            page?.clear()
            show(null)
        } else find(isBackwards = false)
    }

    /**
     * The last answer to come is the one shown, whichever search it is given to: in a PDF GeckoView 162 hands the count of the words
     * sought now to the oldest search still without an answer, and one overtaken by another never gets its own.
     */
    private fun find(isBackwards: Boolean) {
        val since = cleared
        page?.find(sought, isBackwards) { if (since == cleared) show(it) }
    }

    private fun show(matches: Matches?) {
        isMissing = matches?.total == 0
        val text = when {
            matches == null || matches.total < 0 -> ""
            matches.total == 0 -> context.getString(R.string.find_nothing)
            else -> context.getString(InkR.string.page_of, matches.current, matches.total)
        }
        if (label.text.toString() != text) label.text = text
        val canTurn = matches != null && matches.total !in 0..1
        previous.visibility = if (canTurn) VISIBLE else INVISIBLE
        next.visibility = if (canTurn) VISIBLE else INVISIBLE
    }

    /** Opened from the menu, the keyboard has to wait until the menu gives the focus back to this window. */
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && wantsKeyboard) field.post(::showKeyboard)
    }

    private fun showKeyboard() {
        if (!wantsKeyboard) return
        wantsKeyboard = false
        keyboard().showSoftInput(field, 0)
    }

    private fun hideKeyboard() {
        keyboard().hideSoftInputFromWindow(windowToken, 0)
    }

    private fun keyboard() = context.getSystemService(InputMethodManager::class.java)

    private fun matchButton(icon: Int, description: Int, by: Int) = iconButton(context, icon, context.getString(description)).apply {
        iconSizeDp = PageRow.ICON_DP
        minWidth = minHeight
        visibility = INVISIBLE
        setOnClickListener { turn(by) }
    }

    private companion object {
        const val IME = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        const val PADDING_DP = 12f
        const val SEEK_AFTER_MS = 400L
    }
}
