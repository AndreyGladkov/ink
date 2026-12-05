package io.github.andreygladkov.inktasks.task

import androidx.annotation.StringRes
import io.github.andreygladkov.inktasks.R

enum class RepeatChoice(val rule: String, @param:StringRes val label: Int, @param:StringRes val button: Int) {
    DAY("every day", R.string.every_day, R.string.repeat_day),
    WEEKDAY("every weekday", R.string.every_weekday, R.string.repeat_weekday),
    WEEK("every week", R.string.every_week, R.string.repeat_week),
    MONTH("every month", R.string.every_month, R.string.repeat_month),
    YEAR("every year", R.string.every_year, R.string.repeat_year);

    companion object {
        fun of(rule: String?): RepeatChoice? = entries.firstOrNull { it.rule.equals(rule?.trim()?.replace(Regex("""\s+"""), " "), ignoreCase = true) }
    }
}
