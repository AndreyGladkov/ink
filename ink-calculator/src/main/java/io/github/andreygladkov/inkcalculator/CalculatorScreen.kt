package io.github.andreygladkov.inkcalculator

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.inkcalculator.calc.Arithmetic
import io.github.andreygladkov.inkcalculator.calc.CalculatorStore
import io.github.andreygladkov.inkcalculator.calc.DisplayFormat
import io.github.andreygladkov.inkcalculator.calc.Entry
import io.github.andreygladkov.inkcalculator.calc.OPERATORS
import io.github.andreygladkov.inkcalculator.calc.Outcome
import io.github.andreygladkov.inkcalculator.calc.TapeLine
import io.github.andreygladkov.inkcalculator.ui.CalculatorKeypad
import io.github.andreygladkov.inkcalculator.ui.FitTextView
import io.github.andreygladkov.inkcalculator.ui.Key
import kotlin.math.roundToInt

class CalculatorScreen(private val activity: Activity) : LinearLayout(activity) {
    private val store = CalculatorStore.of(activity)
    private val format = DisplayFormat.of(resources.configuration.locales[0])
    private var entry = store.entry
    private var message: Int? = null
    private var fittedTo: Pair<Int, Int>? = null

    /** The newest lines at the bottom, over the keypad; the page row below the keypad turns to older ones. */
    val tape = InkPagedList(activity, anchorEnd = true, dividers = false)
    private val expression = FitTextView(activity, EXPRESSION_SCALES).apply {
        isBold = true
        gravity = Gravity.END
        setOnLongClickListener { copy() }
    }
    private val preview = FitTextView(activity, PREVIEW_SCALES).apply {
        gravity = Gravity.END
        maxLines = 1
    }

    private val keypad = CalculatorKeypad(activity, format.decimalSeparator, ::press)

    init {
        orientation = VERTICAL
        val padding = dp(PADDING_DP)
        setPadding(padding, 0, padding, padding)
        addView(tape, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(expression, wide().apply { topMargin = dp(GAP_DP) })
        addView(preview, wide())
        addView(keypad, wide().apply { topMargin = dp(GAP_DP) })
        showTape()
        show()
    }

    /**
     * The keys must not move under the fingers, so their height is set by the screen and the text size alone. They
     * shrink below their usual least height only where the last row would not fit, as in split screen. The
     * expression then gets the room over them: on one line it leaves place for a line of history, and wrapped it may
     * take that place too. History that has no place for a whole line is hidden rather than cut.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val width = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            fitRows(width, MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom - 2 * dp(GAP_DP))
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun fitRows(width: Int, height: Int) {
        if (fittedTo != width to height) {
            fittedTo = width to height
            keypad.keyHeight = keypad.fullKeyHeight
            val missing = heightOf(keypad, width) + shortEntryHeight(width) - height
            val withHistory = keyHeightWithout(missing + TAPE_LINES * dp(TAPE_LINE_DP)).coerceAtLeast(keypad.minKeyHeight)
            keypad.keyHeight = minOf(withHistory, keyHeightWithout(missing))
            val lineRoom = height - heightOf(keypad, width) - lineHeight(PREVIEW_SCALES, width) - dp(TAPE_LINE_DP)
            expression.scales = EXPRESSION_SCALES.filter { lineHeight(listOf(it), width) <= lineRoom }.ifEmpty { EXPRESSION_SCALES.takeLast(1) }
        }
        val room = height - heightOf(keypad, width) - heightOf(preview, width)
        val twoLines = 2 * lineHeight(EXPRESSION_SCALES.takeLast(1), width)
        expression.roomPx = maxOf(room - dp(TAPE_LINE_DP), minOf(room, twoLines))
        tape.visibility = if (room - heightOf(expression, width) >= dp(TAPE_LINE_DP)) VISIBLE else INVISIBLE
    }

    private fun keyHeightWithout(missing: Int) =
        (keypad.fullKeyHeight - (missing.coerceAtLeast(0) + keypad.rowCount - 1) / keypad.rowCount).coerceAtLeast(0)

    private fun shortEntryHeight(width: Int) = lineHeight(EXPRESSION_SCALES, width) + lineHeight(PREVIEW_SCALES, width)

    private fun lineHeight(scales: List<Float>, width: Int) = heightOf(FitTextView(activity, scales).apply { content = "0" }, width)

    private fun heightOf(view: View, width: Int): Int {
        view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        return view.measuredHeight
    }

    private fun press(key: Key) {
        message = null
        entry = when (key) {
            is Key.Digits -> entry.digits(key.keys)
            is Key.Operator -> entry.operator(key.symbol)
            Key.Point -> entry.point()
            Key.Percent -> entry.percent()
            Key.Erase -> entry.erase()
            Key.Clear -> Entry()
            Key.Equals -> calculated()
        }
        store.entry = entry
        show()
    }

    private fun calculated(): Entry {
        if (!entry.isCalculation || entry.isResult) return entry
        return when (val outcome = entry.evaluate()) {
            is Outcome.Value -> Entry.result(outcome.number).also { result ->
                store.remember(TapeLine(entry.text.trimEnd { it in OPERATORS }, result.text))
                showTape()
            }
            Outcome.DivisionByZero -> entry.also { message = R.string.division_by_zero }
            Outcome.TooLarge -> entry.also { message = R.string.too_large }
            Outcome.Invalid -> entry
        }
    }

    private fun show() {
        expression.content = format.expression(entry.text).trimEnd().ifEmpty { "0" }
        val message = message
        val value = (entry.evaluate() as? Outcome.Value)?.takeIf { entry.isCalculation && !entry.isResult }
        preview.content = when {
            message != null -> activity.getString(message)
            value != null -> "= ${format.number(Arithmetic.shown(value.number))}"
            else -> ""
        }
    }

    private fun showTape() {
        val lines = store.tape()
        tape.setAdapter(object : InkPagedList.Adapter {
            override val count get() = lines.size
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int) = tapeLine(lines[position])
        }, lines.lastIndex.coerceAtLeast(0))
    }

    private fun tapeLine(line: TapeLine) = InkButton(activity).apply {
        text = "${format.expression(line.expression)} = ${format.expression(line.result)}"
        textScale = InkStyle.SECONDARY_SCALE
        isBordered = false
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.START
        minHeight = dp(TAPE_LINE_DP)
        setPadding(0, 0, 0, 0)
        setOnClickListener {
            message = null
            entry = entry.insert(line.result)
            store.entry = entry
            show()
        }
    }

    private fun copy(): Boolean {
        val value = entry.evaluate() as? Outcome.Value ?: return false
        val text = format.copyable(Arithmetic.shown(value.number))
        activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(text, text))
        // Android 13 confirms a copy itself.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(activity, R.string.copied, Toast.LENGTH_SHORT).show()
        return true
    }

    private fun wide() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val TAPE_LINES = 2
        val EXPRESSION_SCALES = listOf(2.5f, 2f, 1.6f, 1.3f)
        val PREVIEW_SCALES = listOf(InkStyle.DISPLAY_SCALE, InkStyle.TITLE_SCALE, 1f)
        const val PADDING_DP = 16f
        const val GAP_DP = 8f
        const val TAPE_LINE_DP = 36f
    }
}
