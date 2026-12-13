package io.github.andreygladkov.ink.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.LinearLayout
import java.time.LocalTime
import kotlin.math.roundToInt

class InkTimeActivity : AutosaveActivity() {
    private lateinit var input: TimeInput

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        input = TimeInput(this, chosen(intent) ?: DEFAULT_TIME, DateFormat.is24HourFormat(this), savedInstanceState?.getBundle(STATE_TIME))
        input.onDone = ::leave
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@InkTimeActivity, intent.getStringExtra(EXTRA_TITLE).orEmpty(), ::leave))
            val padding = dp(PADDING_DP)
            input.setPadding(padding, 0, padding, padding)
            addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
        input.showKeyboard()
    }

    override fun save(): Boolean {
        if (!input.isChanged) return true
        val time = input.time() ?: return false
        setResult(RESULT_OK, Intent().putExtra(EXTRA_TIME, time.toSecondOfDay()))
        return true
    }

    override fun shown() = input.entry

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBundle(STATE_TIME, input.entry.state())
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val EXTRA_TIME = "time"
        private const val EXTRA_TITLE = "title"
        private const val STATE_TIME = "time"
        private const val PADDING_DP = 16f
        private val DEFAULT_TIME = LocalTime.of(9, 0)

        fun intent(context: Context, title: String, time: LocalTime?): Intent =
            Intent(context, InkTimeActivity::class.java)
                .putExtra(EXTRA_TITLE, title)
                .apply { time?.let { putExtra(EXTRA_TIME, it.toSecondOfDay()) } }

        fun chosen(data: Intent?): LocalTime? = data?.takeIf { it.hasExtra(EXTRA_TIME) }?.let { LocalTime.ofSecondOfDay(it.getIntExtra(EXTRA_TIME, 0).toLong()) }
    }
}
