package io.github.andreygladkov.inklauncher.ui

import android.text.Editable
import android.text.Spannable
import android.text.SpannableString
import android.text.TextWatcher
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.search.SearchQuery
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inklauncher.HomeActivity
import io.github.andreygladkov.inklauncher.R

/**
 * A screen's [title], given way to a query field that reports every change of the query while searching; without a title
 * the header shows only then. The magnifier that opens the search, and the cross that closes it in the same place, are
 * [button]s for the end of the screen's page rows.
 */
class SearchHeader(
    private val activity: HomeActivity,
    private val title: String?,
    @StringRes private val hint: Int,
    private val onQuery: (SearchQuery) -> Unit,
) : LinearLayout(activity) {
    private val titleView = InkHeader.title(activity, title.orEmpty())
    private val queryField = InkEditText(activity).apply {
        visibility = GONE
        this.hint = SpannableString(context.getString(this@SearchHeader.hint)).apply {
            setSpan(RelativeSizeSpan(InkStyle.SECONDARY_SCALE), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        setOnEditorActionListener { _, _, _ ->
            hideKeyboard()
            true
        }
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                openedUnasked = false
                onQuery(query)
            }
        })
        setOnFocusChangeListener { _, focused -> onFieldFocus(focused) }
    }
    private val buttons = mutableListOf<InkButton>()
    private var closes = false

    init {
        orientation = VERTICAL
        val center = FrameLayout(activity).apply {
            addView(titleView)
            addView(queryField, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        }
        addView(InkHeader.of(activity, center, null))
        isVisible = title != null
        setOnApplyWindowInsetsListener { _, insets -> insets.also { onKeyboard(it.isVisible(WindowInsets.Type.ime())) } }
    }

    fun button(): View = iconButton(activity, 0, "").apply {
        setOnClickListener { if (closes) close() else open() }
        buttons += this
        showOn(this)
    }

    private fun showOn(button: InkButton) {
        button.icon = if (closes) R.drawable.ic_close else R.drawable.ic_search
        button.contentDescription = activity.getString(if (closes) R.string.close_search else hint)
    }

    private var keyboardShown = false

    /** Opened with the screen and not typed into since: Back leaves the screen instead of the search, keyboard or not. */
    var openedUnasked = false
        private set

    @Suppress("DEPRECATION")
    override fun dispatchKeyEventPreIme(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK || !openedUnasked) return super.dispatchKeyEventPreIme(event)
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) activity.onBackPressed()
        return true
    }

    /** The system back hides the keyboard without taking the focus from the field. */
    private fun onKeyboard(shown: Boolean) {
        if (keyboardShown && !shown) queryField.clearFocus()
        keyboardShown = shown
    }

    private fun onFieldFocus(focused: Boolean) {
        if (!isSearching) return
        if (!focused && query.isEmpty) close() else showCloseButton(focused)
    }

    private fun showCloseButton(shown: Boolean) {
        closes = shown
        buttons.forEach(::showOn)
    }

    fun setTitle(title: String) {
        titleView.text = title
    }

    val isSearching: Boolean get() = queryField.isVisible

    val query: SearchQuery get() = SearchQuery(queryField.text.toString())

    /** False when there was no search to close. */
    fun close(): Boolean {
        if (!isSearching) return false
        openedUnasked = false
        queryField.visibility = GONE
        hideKeyboard()
        if (!queryField.text.isNullOrEmpty()) queryField.text = null
        showCloseButton(false)
        titleView.visibility = VISIBLE
        isVisible = title != null
        return true
    }

    fun hideKeyboard() {
        hideSoftInput()
        queryField.clearFocus()
    }

    private fun hideSoftInput() {
        activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
    }

    override fun onDetachedFromWindow() {
        hideSoftInput()
        super.onDetachedFromWindow()
    }

    fun open(asked: Boolean = true) {
        openedUnasked = !asked
        visibility = VISIBLE
        titleView.visibility = GONE
        queryField.visibility = VISIBLE
        showCloseButton(true)
        activity.showKeyboard(queryField)
    }
}
