package io.github.andreygladkov.inkbrowser.prompts

import android.annotation.SuppressLint
import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.ui.DateInput
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkbrowser.R
import java.util.Locale
import kotlin.math.roundToInt

/** The year of [days], typed at once: a date of birth is hundreds of months away from today. */
@SuppressLint("ViewConstructor")
class YearField(context: Context, private val days: DateInput) : LinearLayout(context) {
    private val field = InkEditText(context).apply {
        isBordered = true
        inputType = InputType.TYPE_CLASS_NUMBER
        filters = arrayOf(InputFilter.LengthFilter(DIGITS))
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        contentDescription = context.getString(R.string.prompt_year)
    }

    init {
        gravity = Gravity.CENTER_VERTICAL
        isFocusableInTouchMode = true
        val density = resources.displayMetrics.density
        val gap = (GAP_DP * density).roundToInt()
        setPadding(0, gap, 0, gap)
        addView(InkTextView(context).apply { setText(R.string.prompt_year) })
        addView(field, LayoutParams((WIDTH_DP * density).roundToInt(), LayoutParams.WRAP_CONTENT).apply { marginStart = gap })
        showYear()
        days.onMonth = { if (!field.isFocused) showYear() }
        field.setOnFocusChangeListener { _, isFocused -> if (isFocused) field.setText("") else showYear() }
        field.setOnEditorActionListener { _, _, _ ->
            leave()
            true
        }
        field.doAfterTextChanged { if (field.isFocused && it?.length == DIGITS) take(it.toString().toInt()) }
    }

    private fun take(year: Int) {
        if (year == 0) return
        days.month = days.month.withYear(year)
        leave()
    }

    private fun leave() {
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
        requestFocus()
    }

    private fun showYear() = field.setText(String.format(Locale.ROOT, "%04d", days.month.year))

    private companion object {
        const val DIGITS = 4
        const val GAP_DP = 12f
        const val WIDTH_DP = 96f
    }
}
